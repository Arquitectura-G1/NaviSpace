-- Internal visibility rules shared by discovery and routing. No runtime grants on these helpers.
CREATE VIEW navispace.visible_floor WITH (security_barrier = true) AS
SELECT f.physical_space_id, f.id
FROM navispace.floor f
JOIN navispace.building b ON (b.physical_space_id, b.id) = (f.physical_space_id, f.building_id)
JOIN navispace.public_space s ON s.id = f.physical_space_id
WHERE f.is_published AND f.is_available AND NOT f.publication_restricted
  AND b.is_published AND b.is_available AND NOT b.publication_restricted;

CREATE VIEW navispace.visible_place WITH (security_barrier = true) AS
SELECT p.physical_space_id, p.organization_id, p.id, p.floor_id, p.navigation_enabled
FROM navispace.place p
JOIN navispace.public_space s ON s.id = p.physical_space_id
LEFT JOIN navispace.visible_floor f ON (f.physical_space_id, f.id) = (p.physical_space_id, p.floor_id)
WHERE p.is_published AND p.is_available AND NOT p.publication_restricted
  AND (p.floor_id IS NULL OR f.id IS NOT NULL);

CREATE VIEW navispace.public_selectable_point WITH (security_barrier = true) AS
SELECT p.physical_space_id, p.id, p.name::text AS name,
       public.ST_X(p.location) AS longitude, public.ST_Y(p.location) AS latitude,
       p.floor_id, p.place_id
FROM navispace.navigation_point p
JOIN navispace.public_space s ON s.id = p.physical_space_id
LEFT JOIN navispace.visible_floor f ON (f.physical_space_id, f.id) = (p.physical_space_id, p.floor_id)
LEFT JOIN navispace.visible_place d ON (d.physical_space_id, d.id) = (p.physical_space_id, p.place_id)
WHERE p.is_published AND p.is_available AND NOT p.publication_restricted
  AND (p.floor_id IS NULL OR f.id IS NOT NULL)
  AND (p.place_id IS NULL OR d.id IS NOT NULL);

GRANT SELECT ON navispace.public_selectable_point TO navispace_runtime;

-- A single statement snapshot includes disconnected points and places independently of edges.
-- V2 enforces verified, available, unrestricted and traversable records when navigation_enabled.
CREATE FUNCTION navispace.navigation_graph(requested_space uuid)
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
    SELECT p.* FROM navispace.public_selectable_point p WHERE p.physical_space_id = requested_space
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
SELECT s.organization_id, 'POINT', p.id, p.floor_id, p.place_id, NULL,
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

ALTER FUNCTION navispace.navigation_graph(uuid) OWNER TO navispace_owner;
REVOKE ALL ON FUNCTION navispace.navigation_graph(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION navispace.navigation_graph(uuid) TO navispace_runtime;
