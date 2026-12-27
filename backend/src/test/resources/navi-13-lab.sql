-- Test data only. Flyway V1-V4 must already be installed in this empty database.
BEGIN;
SET LOCAL ROLE navispace_owner;
DO $$
BEGIN
    IF current_database() <> 'navispace_discovery_http_test'
       OR EXISTS (SELECT 1 FROM navispace.organization)
       OR to_regclass('navispace.public_search_item') IS NULL THEN
        RAISE EXCEPTION 'Empty NAVI-13 HTTP database with Flyway V4 required';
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

INSERT INTO navispace.place_category
    (place_id, organization_id, physical_space_id, category, directory_reference, validation_status, validated_at)
SELECT id, organization_id, physical_space_id, 'Laboratorio', 'TEST-13 synthetic directory', 'VALIDATED', now()
FROM navispace.place WHERE physical_space_id = '13000000-0000-4000-8000-000000000011';
COMMIT;
