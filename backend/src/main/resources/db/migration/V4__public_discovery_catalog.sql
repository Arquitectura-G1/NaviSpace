-- R02: one optional classification per place, supplied by its organization's directory.
-- The source reference and validation record stay private. No backfill from map metadata.
CREATE TABLE navispace.place_category (
    place_id uuid PRIMARY KEY,
    organization_id uuid NOT NULL,
    physical_space_id uuid NOT NULL,
    category text NOT NULL CHECK (
        char_length(category) BETWEEN 1 AND 80
        AND category ~ '[[:alnum:]]' AND category !~ '[[:cntrl:]]'
    ),
    directory_reference text NOT NULL CHECK (directory_reference ~ '[[:graph:]]'),
    validation_status text NOT NULL DEFAULT 'PENDING'
        CHECK (validation_status IN ('PENDING', 'VALIDATED', 'REJECTED')),
    validated_at timestamptz,
    CHECK ((validation_status = 'VALIDATED') = (validated_at IS NOT NULL)),
    FOREIGN KEY (organization_id, place_id) REFERENCES navispace.place (organization_id, id),
    FOREIGN KEY (physical_space_id, place_id) REFERENCES navispace.place (physical_space_id, id)
);

-- A public association alone does not make a point a destination. Keep all selectable
-- points for origins and traversal, and restrict only the graph's destination link.
CREATE VIEW navispace.routing_point WITH (security_barrier = true) AS
SELECT a.physical_space_id, a.id, a.floor_id, a.longitude, a.latitude,
       CASE WHEN n.point_role = 'ACCESS' THEN a.place_id END AS access_place_id
FROM navispace.public_selectable_point a
JOIN navispace.navigation_point n ON (n.physical_space_id, n.id) = (a.physical_space_id, a.id);

-- Preserve the V3 function signature, owner and ACL. Only POINT destination links change.
CREATE OR REPLACE FUNCTION navispace.navigation_graph(requested_space uuid)
RETURNS TABLE (
    organization_id uuid, kind text, id uuid, floor_id uuid, place_id uuid, enabled boolean,
    coordinates double precision[][], from_id uuid, to_id uuid, direction text, connection_type text,
    length_mm bigint, compatibility text, has_evidence boolean, verified_at date
)
LANGUAGE sql STABLE STRICT SECURITY DEFINER
SET search_path = pg_catalog, pg_temp
AS $graph$
WITH scope AS (
    SELECT s.organization_id, s.id
    FROM navispace.physical_space s
    JOIN navispace.public_space v ON v.id = s.id
    WHERE s.id = requested_space
), points AS (
    SELECT p.* FROM navispace.routing_point p WHERE p.physical_space_id = requested_space
)
SELECT s.organization_id, 'SPACE'::text, s.id, NULL::uuid, NULL::uuid, NULL::boolean,
       NULL::double precision[][], NULL::uuid, NULL::uuid, NULL::text, NULL::text,
       NULL::bigint, NULL::text, NULL::boolean, NULL::date
FROM scope s
UNION ALL
SELECT s.organization_id, 'PLACE', p.id, p.floor_id, NULL, p.navigation_enabled,
       NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL
FROM scope s
JOIN navispace.visible_place p ON (p.organization_id, p.physical_space_id) = (s.organization_id, s.id)
UNION ALL
SELECT s.organization_id, 'POINT', p.id, p.floor_id, p.access_place_id, NULL,
       ARRAY[[p.longitude, p.latitude]], NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL
FROM scope s JOIN points p ON p.physical_space_id = s.id
UNION ALL
SELECT s.organization_id, 'SEGMENT', e.id, NULL, NULL, e.navigation_enabled,
       ARRAY(SELECT ARRAY[public.ST_X(v.geom), public.ST_Y(v.geom)]
             FROM public.ST_DumpPoints(e.geometry) v ORDER BY v.path),
       e.from_point_id, e.to_point_id, e.direction, e.connection_type,
       (e.length_m * 1000)::bigint, m.compatibility_status, m.evidence_ref IS NOT NULL, m.verified_at
FROM scope s
JOIN navispace.navigation_segment e ON e.physical_space_id = s.id
JOIN points a ON a.id = e.from_point_id
JOIN points b ON b.id = e.to_point_id
LEFT JOIN navispace.segment_mobility m ON m.segment_id = e.id AND m.mobility_code = 'STEP_FREE'
WHERE e.navigation_enabled AND e.transitability_verified AND e.verification_status = 'VERIFIED'
  AND e.is_published AND e.is_available AND NOT e.publication_restricted
  AND NOT e.blocked AND NOT e.navigation_restricted;
$graph$;

-- R03 has no published service source yet. Keep the projection limited to actual places.
CREATE VIEW navispace.public_search_item WITH (security_barrier = true) AS
SELECT p.physical_space_id, 'PLACE'::text AS kind, p.id, p.name::text AS name,
       p.code::text AS code, c.category, p.id AS place_id, p.floor_id,
       v.navigation_enabled AND EXISTS (
           SELECT 1
           FROM navispace.routing_point a
           WHERE a.physical_space_id = p.physical_space_id AND a.access_place_id = p.id
             AND a.floor_id IS NOT DISTINCT FROM p.floor_id
       ) AS navigable,
       public.ST_X(p.location) AS longitude, public.ST_Y(p.location) AS latitude
FROM navispace.visible_place v
JOIN navispace.place p ON p.id = v.id AND p.physical_space_id = v.physical_space_id
JOIN navispace.place_category c ON c.place_id = p.id
    AND c.organization_id = v.organization_id AND c.physical_space_id = v.physical_space_id
WHERE c.validation_status = 'VALIDATED';

GRANT SELECT ON navispace.public_search_item TO navispace_runtime;
