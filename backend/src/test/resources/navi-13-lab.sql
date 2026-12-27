-- Test-only PLACE projection for a fresh, isolated database after Flyway V1-V3.
-- The pilot, shared migrations and production grants must remain untouched.
BEGIN;
SET LOCAL ROLE navispace_owner;
DO $$
BEGIN
    IF current_database() <> 'navispace_discovery_http_test'
       OR EXISTS (SELECT 1 FROM navispace.organization)
       OR to_regclass('navispace.public_search_item') IS NOT NULL THEN
        RAISE EXCEPTION 'Empty NAVI-13 HTTP database with no search view required';
    END IF;
END $$;

INSERT INTO navispace.organization (id, name)
VALUES ('13000000-0000-4000-8000-000000000001', 'NAVI-13 synthetic organization');

INSERT INTO navispace.physical_space (id, organization_id, code, name, is_published, is_available)
VALUES ('13000000-0000-4000-8000-000000000011', '13000000-0000-4000-8000-000000000001',
        'TEST-13', 'NAVI-13 synthetic space', true, true);

INSERT INTO navispace.place (id, organization_id, physical_space_id, name, code, place_type,
                             verification_status, is_published, is_available, navigation_enabled)
SELECT ('13000000-0000-4000-8000-0000000000' || n)::uuid, s.organization_id, s.id,
       label, code_value, 'OUTDOOR', 'VERIFIED', true, true, true
FROM navispace.physical_space s
CROSS JOIN (VALUES (21, 'Laboratorio de Hidráulica', 'LAB-HID'),
                   (22, 'Laboratorio sin acceso disponible', 'LAB-OFF')) AS f(n, label, code_value)
WHERE s.code = 'TEST-13';

INSERT INTO navispace.navigation_point (id, physical_space_id, place_id, name, point_role,
                                        location, verification_status, is_published, is_available)
SELECT ('13000000-0000-4000-8000-0000000000' || n)::uuid, s.id, p.id, label, role_name,
       public.ST_SetSRID(public.ST_Point(x, 0), 4326), 'VERIFIED', true, available
FROM navispace.physical_space s
CROSS JOIN (VALUES (31, 'Entrada de la facultad', 'ENTRY', NULL, 0, true),
                   (32, 'Puerta de Hidráulica', 'ACCESS', 'LAB-HID', 0.001, true),
                   (33, 'Puerta no disponible', 'ACCESS', 'LAB-OFF', 0.002, false)
           ) AS f(n, label, role_name, place_code, x, available)
LEFT JOIN navispace.place p ON p.physical_space_id = s.id AND p.code = place_code
WHERE s.code = 'TEST-13';

-- Explicit test taxonomy only. Never derive a business category from INDOOR/OUTDOOR.
CREATE VIEW navispace.public_search_item WITH (security_barrier = true) AS
WITH categories(place_id, category) AS (
    VALUES ('13000000-0000-4000-8000-000000000021'::uuid, 'Laboratorio'::text),
           ('13000000-0000-4000-8000-000000000022'::uuid, 'Laboratorio'::text)
)
SELECT p.physical_space_id, 'PLACE'::text AS kind, p.id, p.name, p.code, c.category,
       p.id AS place_id, p.floor_id,
       v.navigation_enabled AND EXISTS (
           SELECT 1 FROM navispace.public_selectable_point a
           JOIN navispace.navigation_point n ON (n.physical_space_id, n.id) = (a.physical_space_id, a.id)
           WHERE (a.physical_space_id, a.place_id) = (p.physical_space_id, p.id)
             AND a.floor_id IS NOT DISTINCT FROM p.floor_id AND n.point_role = 'ACCESS'
       ) AS navigable,
       public.ST_X(p.location) AS longitude, public.ST_Y(p.location) AS latitude
FROM navispace.visible_place v
JOIN navispace.place p ON (p.physical_space_id, p.id) = (v.physical_space_id, v.id)
JOIN categories c ON c.place_id = p.id;

GRANT SELECT ON navispace.public_search_item TO navispace_runtime;
COMMIT;
