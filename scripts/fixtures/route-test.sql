-- Synthetic network for NAVI-17 only. Run once after Flyway V4 in an empty test database.
BEGIN;
SET LOCAL ROLE navispace_owner;
DO $$
BEGIN
    IF current_database() <> 'navispace_route_test'
       OR EXISTS (SELECT 1 FROM navispace.organization)
       OR to_regclass('navispace.public_search_item') IS NULL THEN
        RAISE EXCEPTION 'Empty navispace_route_test with Flyway V4 required';
    END IF;
END $$;

INSERT INTO navispace.organization (name) VALUES ('NAVI-17 synthetic organization');
INSERT INTO navispace.physical_space (organization_id, code, name, is_published, is_available)
SELECT id, 'TEST-17', 'Synthetic route network', true, true FROM navispace.organization;

INSERT INTO navispace.building (physical_space_id, name, footprint, is_published, is_available)
SELECT id, 'Synthetic building', public.ST_Multi(public.ST_MakeEnvelope(0.002, 0, 0.003, 0.001, 4326)), true, true
FROM navispace.physical_space WHERE code = 'TEST-17';

INSERT INTO navispace.place (physical_space_id, organization_id, code, name, place_type,
                             verification_status, is_published, is_available, navigation_enabled)
SELECT s.id, s.organization_id, v.code, v.name, 'OUTDOOR', 'VERIFIED', true, true, true
FROM navispace.physical_space s
CROSS JOIN (VALUES ('LAB', 'Laboratorio de Hidráulica'), ('ISOLATED', 'Destino aislado')) v(code, name)
WHERE s.code = 'TEST-17';

INSERT INTO navispace.place_category (place_id, organization_id, physical_space_id,
    category, directory_reference, validation_status, validated_at)
SELECT id, organization_id, physical_space_id, 'Prueba', 'TEST-17 synthetic directory', 'VALIDATED', now()
FROM navispace.place;

INSERT INTO navispace.navigation_point (physical_space_id, cartographic_key, name, point_role, place_id,
                                        location, verification_status, is_published, is_available)
SELECT s.id, v.key, v.name, v.role, p.id, public.ST_Point(v.x, 0, 4326), 'VERIFIED', true, true
FROM navispace.physical_space s
CROSS JOIN (VALUES ('start', 'Entrada de la facultad', 'ENTRY', NULL, 0),
                   ('mid', 'Cruce', 'JUNCTION', NULL, 0.001),
                   ('end', 'Puerta del laboratorio', 'ACCESS', 'LAB', 0.002),
                   ('isolated', 'Puerta aislada', 'ACCESS', 'ISOLATED', 0.004)) v(key, name, role, code, x)
LEFT JOIN navispace.place p ON p.physical_space_id = s.id AND p.code = v.code
WHERE s.code = 'TEST-17';

INSERT INTO navispace.navigation_segment (physical_space_id, from_point_id, to_point_id, geometry,
    length_m, length_method, direction, connection_type, transitability_verified, navigation_enabled,
    verification_status, is_published, is_available)
SELECT a.physical_space_id, a.id, b.id, public.ST_MakeLine(a.location, b.location),
       v.meters, 'SYNTHETIC', 'FORWARD', 'PATH', true, true, 'VERIFIED', true, true
FROM (VALUES ('start', 'mid', 111.319), ('mid', 'end', 111.320)) v(source, target, meters)
JOIN navispace.navigation_point a ON a.cartographic_key = v.source
JOIN navispace.navigation_point b ON b.physical_space_id = a.physical_space_id AND b.cartographic_key = v.target;
COMMIT;
