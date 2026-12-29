-- NAVI-11. Fixtures sintéticos exclusivos de la base de integración.
INSERT INTO navispace.organization (id, code, name) VALUES
    ('21110000-0000-4000-8000-000000000001', 'NAVI11-TEST-A', 'Organización de prueba A'),
    ('21110000-0000-4000-8000-000000000002', 'NAVI11-TEST-B', 'Organización de prueba B')
ON CONFLICT (id) DO NOTHING;

INSERT INTO navispace.physical_space (id, organization_id, name, is_published, is_available, publication_restricted) VALUES
    ('21110000-0000-4000-8000-000000000011', '21110000-0000-4000-8000-000000000001', 'A Espacio de prueba', true, true, false),
    ('21110000-0000-4000-8000-000000000012', '21110000-0000-4000-8000-000000000002', 'B Espacio vacío', true, true, false),
    ('21110000-0000-4000-8000-000000000013', '21110000-0000-4000-8000-000000000001', 'C Espacio restringido', true, true, true),
    ('21110000-0000-4000-8000-000000000014', '21110000-0000-4000-8000-000000000001', 'D Espacio borrador', false, true, false),
    ('21110000-0000-4000-8000-000000000015', '21110000-0000-4000-8000-000000000001', 'E Espacio no disponible', true, false, false)
ON CONFLICT (id) DO NOTHING;

INSERT INTO navispace.building (id, physical_space_id, name, footprint, is_published, is_available, publication_restricted) VALUES
    ('21110000-0000-4000-8000-000000000021', '21110000-0000-4000-8000-000000000011', 'Visible exterior',
        public.ST_Multi(public.ST_MakeEnvelope(0, 0, 0.001, 0.001, 4326)), true, true, false),
    ('21110000-0000-4000-8000-000000000022', '21110000-0000-4000-8000-000000000012', 'Edificio sin huella',
        NULL, true, true, false),
    ('21110000-0000-4000-8000-000000000023', '21110000-0000-4000-8000-000000000011', 'Edificio restringido',
        public.ST_Multi(public.ST_MakeEnvelope(0, 0, 0.002, 0.002, 4326)), true, true, true)
ON CONFLICT (id) DO NOTHING;

INSERT INTO navispace.floor (id, physical_space_id, building_id, name, level_code, sort_order, footprint, is_published, is_available) VALUES
    ('21110000-0000-4000-8000-000000000031', '21110000-0000-4000-8000-000000000011', '21110000-0000-4000-8000-000000000021',
        'Nivel público', 'PB', 0, public.ST_Multi(public.ST_MakeEnvelope(0, 0, 0.001, 0.001, 4326)), true, true),
    ('21110000-0000-4000-8000-000000000032', '21110000-0000-4000-8000-000000000012', '21110000-0000-4000-8000-000000000022',
        'Nivel de otra organización', 'PB', 0, public.ST_Multi(public.ST_MakeEnvelope(1, 1, 1.001, 1.001, 4326)), true, true),
    ('21110000-0000-4000-8000-000000000033', '21110000-0000-4000-8000-000000000011', '21110000-0000-4000-8000-000000000023',
        'Nivel en edificio restringido', 'PB', 0, public.ST_Multi(public.ST_MakeEnvelope(0, 0, 0.002, 0.002, 4326)), true, true)
ON CONFLICT (id) DO NOTHING;

INSERT INTO navispace.place (id, organization_id, physical_space_id, floor_id, name, place_type, location,
    is_published, is_available, publication_restricted) VALUES
    ('21110000-0000-4000-8000-000000000041', '21110000-0000-4000-8000-000000000001', '21110000-0000-4000-8000-000000000011',
        NULL, 'Exterior público', 'OUTDOOR', public.ST_Point(0, 0, 4326), true, true, false),
    ('21110000-0000-4000-8000-000000000042', '21110000-0000-4000-8000-000000000001', '21110000-0000-4000-8000-000000000011',
        '21110000-0000-4000-8000-000000000031', 'Lugar interior', 'INDOOR', public.ST_Point(0, 0, 4326), true, true, false),
    ('21110000-0000-4000-8000-000000000043', '21110000-0000-4000-8000-000000000001', '21110000-0000-4000-8000-000000000011',
        NULL, 'Exterior restringido', 'OUTDOOR', public.ST_Point(0, 0, 4326), true, true, true),
    ('21110000-0000-4000-8000-000000000044', '21110000-0000-4000-8000-000000000001', '21110000-0000-4000-8000-000000000011',
        '21110000-0000-4000-8000-000000000033', 'Lugar en edificio restringido', 'INDOOR', public.ST_Point(0, 0, 4326), true, true, false)
ON CONFLICT (id) DO NOTHING;
