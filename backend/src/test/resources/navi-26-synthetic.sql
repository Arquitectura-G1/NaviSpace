-- Disposable test networks only. No pilot or institutional records are changed.
INSERT INTO navispace.organization (id, name) VALUES
    ('26000000-0000-4000-8000-000000000001', 'Discovery test'), ('26000000-0000-4000-8000-000000000002', 'Other test organization');

INSERT INTO navispace.physical_space (id, organization_id, name, is_published, is_available) VALUES
    ('26000000-0000-4000-8000-000000000011', '26000000-0000-4000-8000-000000000001', 'Discovery test', true, true),
    ('26000000-0000-4000-8000-000000000012', '26000000-0000-4000-8000-000000000001', 'Empty catalog', true, true),
    ('26000000-0000-4000-8000-000000000013', '26000000-0000-4000-8000-000000000002', 'Other institution', true, true),
    ('26000000-0000-4000-8000-000000000014', '26000000-0000-4000-8000-000000000001', 'Hidden space', false, true);

INSERT INTO navispace.building (id, physical_space_id, name, is_published, is_available)
VALUES ('26000000-0000-4000-8000-000000000051', '26000000-0000-4000-8000-000000000011', 'Test building', true, true);

INSERT INTO navispace.floor (id, physical_space_id, building_id, level_code, name, sort_order, is_published, is_available)
VALUES ('26000000-0000-4000-8000-000000000052', '26000000-0000-4000-8000-000000000011', '26000000-0000-4000-8000-000000000051', '1', 'Test floor', 1, true, true);

INSERT INTO navispace.place (id, organization_id, physical_space_id, name, code, place_type, floor_id,
    location, verification_status, is_published, is_available, publication_restricted, navigation_enabled)
SELECT fixture.id::uuid, s.organization_id, s.id, fixture.label, fixture.code,
       CASE WHEN floor IS NULL THEN 'OUTDOOR' ELSE 'INDOOR' END, floor::uuid,
       CASE WHEN fixture.code = 'TEST-H' THEN public.ST_Point(-78.5, -0.2, 4326) END,
       'VERIFIED', published, available, restricted, enabled
FROM (VALUES
    ('26000000-0000-4000-8000-000000000021', '26000000-0000-4000-8000-000000000011', 'Laboratorio de Hidráulica', 'TEST-H', NULL, true, true, false, true),
    ('26000000-0000-4000-8000-000000000023', '26000000-0000-4000-8000-000000000011', 'Sala de prueba', NULL, NULL, true, true, false, false),
    ('26000000-0000-4000-8000-000000000022', '26000000-0000-4000-8000-000000000011', 'Sala de prueba', NULL, NULL, true, true, false, true),
    ('26000000-0000-4000-8000-000000000024', '26000000-0000-4000-8000-000000000011', 'Hidráulica privada', NULL, NULL, true, true, true, false),
    ('26000000-0000-4000-8000-000000000025', '26000000-0000-4000-8000-000000000011', 'Hidráulica cerrada', NULL, NULL, true, false, false, false),
    ('26000000-0000-4000-8000-000000000026', '26000000-0000-4000-8000-000000000011', 'Hidráulica borrador', NULL, NULL, false, true, false, false),
    ('26000000-0000-4000-8000-000000000027', '26000000-0000-4000-8000-000000000012', 'Hidráulica sin categoría', NULL, NULL, true, true, false, false),
    ('26000000-0000-4000-8000-000000000028', '26000000-0000-4000-8000-000000000013', 'Hidráulica externa', NULL, NULL, true, true, false, false),
    ('26000000-0000-4000-8000-000000000029', '26000000-0000-4000-8000-000000000014', 'Hidráulica oculta', NULL, NULL, true, true, false, false),
    ('26000000-0000-4000-8000-000000000030', '26000000-0000-4000-8000-000000000011', 'Aula de prueba', NULL, '26000000-0000-4000-8000-000000000052', true, true, false, true)
) AS fixture(id, space, label, code, floor, published, available, restricted, enabled)
JOIN navispace.physical_space s ON s.id = fixture.space::uuid;

INSERT INTO navispace.navigation_point (id, physical_space_id, place_id, name, point_role, location,
    verification_status, is_published, is_available)
SELECT point::uuid, '26000000-0000-4000-8000-000000000011', destination::uuid, label, role_name, public.ST_Point(-78.5, -0.2, 4326),
       'VERIFIED', true, available
FROM (VALUES
    ('26000000-0000-4000-8000-000000000031', '26000000-0000-4000-8000-000000000021', 'Puerta de Hidráulica', 'ACCESS', true),
    ('26000000-0000-4000-8000-000000000032', '26000000-0000-4000-8000-000000000022', 'Puerta cerrada', 'ACCESS', false),
    ('26000000-0000-4000-8000-000000000033', '26000000-0000-4000-8000-000000000022', 'Cruce', 'JUNCTION', true),
    ('26000000-0000-4000-8000-000000000034', '26000000-0000-4000-8000-000000000023', 'Acceso de prueba', 'ACCESS', true),
    ('26000000-0000-4000-8000-000000000035', '26000000-0000-4000-8000-000000000030', 'Puerta exterior', 'ACCESS', true)
) AS fixture(point, destination, label, role_name, available);

INSERT INTO navispace.place_category
    (place_id, organization_id, physical_space_id, category, directory_reference, validation_status, validated_at)
SELECT p.id, p.organization_id, p.physical_space_id,
       CASE WHEN p.code = 'TEST-H' THEN 'Laboratorio' ELSE 'Práctica' END,
       'NAVI-26 synthetic directory', 'VALIDATED', now()
FROM navispace.place p
WHERE p.physical_space_id IN ('26000000-0000-4000-8000-000000000011', '26000000-0000-4000-8000-000000000013', '26000000-0000-4000-8000-000000000014');
