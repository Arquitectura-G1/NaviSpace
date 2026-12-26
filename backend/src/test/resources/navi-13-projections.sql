-- Only for a NEW, EMPTY disposable database named navispace_discovery_test.
-- Standalone contract fixture. Never run against the pilot or Flyway schema.
BEGIN;
DO $$
BEGIN
    IF current_database() <> 'navispace_discovery_test' THEN
        RAISE EXCEPTION 'Dedicated discovery fixture database required';
    END IF;
END $$;
CREATE SCHEMA navispace;
CREATE VIEW navispace.public_space AS
SELECT ('00000000-0000-0000-0000-00000000000' || n)::uuid AS id FROM generate_series(1, 3) n;

CREATE VIEW navispace.public_selectable_point AS
SELECT id AS physical_space_id, ('10000000' || substr(id::text, 9))::uuid AS id,
       'Entrada'::text AS name, -78.5::float8 AS longitude, -0.2::float8 AS latitude,
       NULL::uuid AS floor_id, NULL::uuid AS place_id
FROM navispace.public_space WHERE right(id::text, 1) <> '3';

CREATE VIEW navispace.public_search_item AS
SELECT id AS physical_space_id, 'PLACE'::text AS kind, ('20000000' || substr(id::text, 9))::uuid AS id,
       'Hidráulica'::text AS name, 'H-1'::text AS code, 'Laboratorio'::text AS category,
       ('20000000' || substr(id::text, 9))::uuid AS place_id, NULL::uuid AS floor_id,
       false AS navigable, NULL::float8 AS longitude, NULL::float8 AS latitude
FROM navispace.public_space WHERE right(id::text, 1) <> '3';

GRANT USAGE ON SCHEMA navispace TO navispace_runtime;
GRANT SELECT ON navispace.public_space, navispace.public_selectable_point,
    navispace.public_search_item TO navispace_runtime;
COMMIT;
