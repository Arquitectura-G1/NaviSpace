-- Disposable V4 database. Each space belongs to a different test organization.
BEGIN;
SET LOCAL ROLE navispace_owner;
DO $$
BEGIN
    IF current_database() <> 'navispace_discovery_test'
       OR EXISTS (SELECT 1 FROM navispace.organization)
       OR to_regclass('navispace.public_search_item') IS NULL THEN
        RAISE EXCEPTION 'Empty NAVI-13 scope database with Flyway V4 required';
    END IF;
END $$;

INSERT INTO navispace.organization (id, name)
SELECT ('30000000-0000-4000-8000-00000000000' || n)::uuid, 'Test organization ' || n
FROM generate_series(1, 3) n;

INSERT INTO navispace.physical_space (id, organization_id, name, is_published, is_available)
SELECT ('00000000-0000-0000-0000-00000000000' || n)::uuid,
       ('30000000-0000-4000-8000-00000000000' || n)::uuid, 'Test space ' || n, true, true
FROM generate_series(1, 3) n;

INSERT INTO navispace.navigation_point
    (physical_space_id, name, point_role, location, is_published, is_available)
SELECT id, 'Entrada', 'ENTRY', public.ST_Point(-78.5, -0.2, 4326), true, true
FROM navispace.physical_space WHERE name <> 'Test space 3';

INSERT INTO navispace.place
    (id, physical_space_id, organization_id, name, code, place_type, is_published, is_available)
SELECT ('20000000' || substr(id::text, 9))::uuid, id, organization_id,
       'Hidráulica', 'H-1', 'OUTDOOR', true, true
FROM navispace.physical_space WHERE name <> 'Test space 3';

INSERT INTO navispace.place_category
    (place_id, organization_id, physical_space_id, category, directory_reference, validation_status, validated_at)
SELECT id, organization_id, physical_space_id, 'Laboratorio', 'NAVI-13 synthetic directory', 'VALIDATED', now()
FROM navispace.place;
COMMIT;
