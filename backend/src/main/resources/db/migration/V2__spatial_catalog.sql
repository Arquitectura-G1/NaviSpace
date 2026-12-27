CREATE FUNCTION navispace.valid_map_geometry(value public.geometry)
RETURNS boolean LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
RETURN NOT public.ST_IsEmpty(value)
    AND public.ST_IsValid(value)
    AND public.ST_CoveredBy(value, public.ST_MakeEnvelope(-180, -90, 180, 90, 4326));

REVOKE EXECUTE ON FUNCTION navispace.valid_map_geometry(public.geometry) FROM PUBLIC;

CREATE TABLE navispace.organization (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(64) UNIQUE CHECK (btrim(code) <> ''),
    name varchar(150) NOT NULL CHECK (btrim(name) <> ''),
    description text,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE navispace.physical_space (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id uuid NOT NULL REFERENCES navispace.organization ON DELETE RESTRICT,
    code varchar(64) CHECK (btrim(code) <> ''),
    name varchar(150) NOT NULL CHECK (btrim(name) <> ''),
    description text,
    boundary public.geometry(MultiPolygon, 4326) CHECK (navispace.valid_map_geometry(boundary)),
    mapping_metadata jsonb NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(mapping_metadata) = 'object'),
    verification_status varchar(20) NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (verification_status IN ('UNVERIFIED', 'ESTIMATED', 'VERIFIED')),
    is_published boolean NOT NULL DEFAULT false,
    is_available boolean NOT NULL DEFAULT false,
    publication_restricted boolean NOT NULL DEFAULT false,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (organization_id, code),
    UNIQUE (organization_id, id)
);

CREATE TABLE navispace.building (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    physical_space_id uuid NOT NULL REFERENCES navispace.physical_space ON DELETE RESTRICT,
    code varchar(64) CHECK (btrim(code) <> ''),
    name varchar(150) NOT NULL CHECK (btrim(name) <> ''),
    footprint public.geometry(MultiPolygon, 4326) CHECK (navispace.valid_map_geometry(footprint)),
    height_m numeric(8, 2) CHECK (height_m >= 0 AND height_m <> 'NaN'),
    height_verification varchar(20) CHECK (height_verification IN ('ESTIMATED', 'VERIFIED')),
    mapping_metadata jsonb NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(mapping_metadata) = 'object'),
    verification_status varchar(20) NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (verification_status IN ('UNVERIFIED', 'ESTIMATED', 'VERIFIED')),
    is_published boolean NOT NULL DEFAULT false,
    is_available boolean NOT NULL DEFAULT false,
    publication_restricted boolean NOT NULL DEFAULT false,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((height_m IS NULL) = (height_verification IS NULL)),
    UNIQUE (physical_space_id, code),
    UNIQUE (physical_space_id, id)
);

CREATE TABLE navispace.floor (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    physical_space_id uuid NOT NULL,
    building_id uuid NOT NULL,
    level_code varchar(32) NOT NULL CHECK (btrim(level_code) <> ''),
    name varchar(100) NOT NULL CHECK (btrim(name) <> ''),
    sort_order integer NOT NULL,
    footprint public.geometry(MultiPolygon, 4326) CHECK (navispace.valid_map_geometry(footprint)),
    mapping_metadata jsonb NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(mapping_metadata) = 'object'),
    verification_status varchar(20) NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (verification_status IN ('UNVERIFIED', 'ESTIMATED', 'VERIFIED')),
    is_published boolean NOT NULL DEFAULT false,
    is_available boolean NOT NULL DEFAULT false,
    publication_restricted boolean NOT NULL DEFAULT false,
    FOREIGN KEY (physical_space_id, building_id) REFERENCES navispace.building (physical_space_id, id) ON DELETE RESTRICT,
    UNIQUE (building_id, level_code),
    UNIQUE (physical_space_id, id)
);

CREATE TABLE navispace.place (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id uuid NOT NULL,
    physical_space_id uuid NOT NULL,
    floor_id uuid,
    code varchar(64) CHECK (btrim(code) <> ''),
    name varchar(150) NOT NULL CHECK (btrim(name) <> ''),
    place_type varchar(20) NOT NULL CHECK (place_type IN ('INDOOR', 'OUTDOOR')),
    location public.geometry(Point, 4326) CHECK (navispace.valid_map_geometry(location)),
    footprint public.geometry(MultiPolygon, 4326) CHECK (navispace.valid_map_geometry(footprint)),
    mapping_metadata jsonb NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(mapping_metadata) = 'object'),
    verification_status varchar(20) NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (verification_status IN ('UNVERIFIED', 'ESTIMATED', 'VERIFIED')),
    is_published boolean NOT NULL DEFAULT false,
    is_available boolean NOT NULL DEFAULT false,
    publication_restricted boolean NOT NULL DEFAULT false,
    navigation_enabled boolean NOT NULL DEFAULT false,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((place_type = 'INDOOR') = (floor_id IS NOT NULL)),
    CHECK (NOT navigation_enabled OR (is_published AND is_available AND NOT publication_restricted
        AND verification_status = 'VERIFIED')),
    FOREIGN KEY (organization_id, physical_space_id) REFERENCES navispace.physical_space (organization_id, id) ON DELETE RESTRICT,
    FOREIGN KEY (physical_space_id, floor_id) REFERENCES navispace.floor (physical_space_id, id) ON DELETE RESTRICT,
    UNIQUE (physical_space_id, code),
    UNIQUE (physical_space_id, id),
    UNIQUE (organization_id, id)
);

CREATE TABLE navispace.navigation_point (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    physical_space_id uuid NOT NULL REFERENCES navispace.physical_space ON DELETE RESTRICT,
    floor_id uuid,
    place_id uuid,
    cartographic_key varchar(64) CHECK (btrim(cartographic_key) <> ''),
    name varchar(150) CHECK (btrim(name) <> ''),
    point_role varchar(20) NOT NULL CHECK (point_role IN ('ENTRY', 'JUNCTION', 'ACCESS', 'CONNECTION')),
    location public.geometry(Point, 4326) NOT NULL CHECK (navispace.valid_map_geometry(location)),
    mapping_metadata jsonb NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(mapping_metadata) = 'object'),
    verification_status varchar(20) NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (verification_status IN ('UNVERIFIED', 'ESTIMATED', 'VERIFIED')),
    is_published boolean NOT NULL DEFAULT false,
    is_available boolean NOT NULL DEFAULT false,
    publication_restricted boolean NOT NULL DEFAULT false,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (physical_space_id, floor_id) REFERENCES navispace.floor (physical_space_id, id) ON DELETE RESTRICT,
    FOREIGN KEY (physical_space_id, place_id) REFERENCES navispace.place (physical_space_id, id) ON DELETE RESTRICT,
    UNIQUE (physical_space_id, cartographic_key),
    UNIQUE (physical_space_id, id)
);

CREATE TABLE navispace.navigation_segment (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    physical_space_id uuid NOT NULL REFERENCES navispace.physical_space ON DELETE RESTRICT,
    from_point_id uuid NOT NULL,
    to_point_id uuid NOT NULL,
    cartographic_key varchar(64) CHECK (btrim(cartographic_key) <> ''),
    geometry public.geometry(LineString, 4326) CHECK (navispace.valid_map_geometry(geometry)),
    length_m numeric(12, 3) NOT NULL CHECK (length_m > 0 AND length_m <> 'NaN'),
    length_method varchar(32) NOT NULL CHECK (btrim(length_method) <> ''),
    direction varchar(20) NOT NULL CHECK (direction IN ('FORWARD', 'BIDIRECTIONAL')),
    connection_type varchar(32),
    blocked boolean NOT NULL DEFAULT false,
    navigation_restricted boolean NOT NULL DEFAULT false,
    transitability_verified boolean NOT NULL DEFAULT false,
    navigation_enabled boolean NOT NULL DEFAULT false,
    mapping_metadata jsonb NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(mapping_metadata) = 'object'),
    verification_status varchar(20) NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (verification_status IN ('UNVERIFIED', 'ESTIMATED', 'VERIFIED')),
    is_published boolean NOT NULL DEFAULT false,
    is_available boolean NOT NULL DEFAULT false,
    publication_restricted boolean NOT NULL DEFAULT false,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (from_point_id <> to_point_id),
    CHECK (NOT navigation_enabled OR (transitability_verified AND is_published AND is_available
        AND NOT blocked AND NOT navigation_restricted AND NOT publication_restricted
        AND verification_status = 'VERIFIED')),
    FOREIGN KEY (physical_space_id, from_point_id) REFERENCES navispace.navigation_point (physical_space_id, id) ON DELETE RESTRICT,
    FOREIGN KEY (physical_space_id, to_point_id) REFERENCES navispace.navigation_point (physical_space_id, id) ON DELETE RESTRICT,
    UNIQUE (physical_space_id, cartographic_key)
);

CREATE TABLE navispace.segment_mobility (
    segment_id uuid NOT NULL REFERENCES navispace.navigation_segment ON DELETE RESTRICT,
    mobility_code varchar(64) NOT NULL CHECK (btrim(mobility_code) <> ''),
    compatibility_status varchar(20) NOT NULL CHECK (compatibility_status IN ('COMPATIBLE', 'INCOMPATIBLE', 'UNKNOWN')),
    evidence_ref text CHECK (btrim(evidence_ref) <> ''),
    verified_at date,
    CHECK ((verified_at IS NULL) = (evidence_ref IS NULL)),
    CHECK (compatibility_status <> 'COMPATIBLE' OR verified_at IS NOT NULL),
    PRIMARY KEY (segment_id, mobility_code)
);

CREATE INDEX floor_building_scope_idx ON navispace.floor (physical_space_id, building_id);
CREATE INDEX place_floor_scope_idx ON navispace.place (physical_space_id, floor_id);
CREATE INDEX point_floor_scope_idx ON navispace.navigation_point (physical_space_id, floor_id);
CREATE INDEX point_place_scope_idx ON navispace.navigation_point (physical_space_id, place_id);
CREATE INDEX segment_from_scope_idx ON navispace.navigation_segment (physical_space_id, from_point_id);
CREATE INDEX segment_to_scope_idx ON navispace.navigation_segment (physical_space_id, to_point_id);

CREATE VIEW navispace.public_space WITH (security_barrier = true) AS
SELECT id, name, code, description
FROM navispace.physical_space
WHERE is_published AND is_available AND NOT publication_restricted;

CREATE VIEW navispace.public_map_feature WITH (security_barrier = true) AS
WITH visible_building AS (
    SELECT b.* FROM navispace.building b
    JOIN navispace.public_space s ON s.id = b.physical_space_id
    WHERE b.is_published AND b.is_available AND NOT b.publication_restricted
), visible_floor AS (
    SELECT f.* FROM navispace.floor f
    JOIN visible_building b ON b.physical_space_id = f.physical_space_id AND b.id = f.building_id
    WHERE f.is_published AND f.is_available AND NOT f.publication_restricted
)
SELECT s.id AS physical_space_id, s.id, 'SPACE_BOUNDARY'::text AS kind, s.name, NULL::uuid AS floor_id,
       NULL::uuid AS building_id, NULL::numeric AS height_m, NULL::varchar AS height_verification,
       NULL::boolean AS navigable, s.boundary::public.geometry AS geometry
FROM navispace.physical_space s
JOIN navispace.public_space p ON p.id = s.id
WHERE s.boundary IS NOT NULL
UNION ALL
SELECT b.physical_space_id, b.id, 'BUILDING', b.name, NULL, b.id, b.height_m, b.height_verification, NULL, b.footprint
FROM visible_building b WHERE b.footprint IS NOT NULL
UNION ALL
SELECT f.physical_space_id, f.id, 'FLOOR', f.name, f.id, f.building_id, NULL, NULL, NULL, f.footprint
FROM visible_floor f WHERE f.footprint IS NOT NULL
UNION ALL
SELECT p.physical_space_id, p.id, 'PLACE', p.name, p.floor_id, f.building_id, NULL, NULL,
       p.navigation_enabled, COALESCE(p.footprint::public.geometry, p.location::public.geometry)
FROM navispace.place p
JOIN navispace.public_space s ON s.id = p.physical_space_id
LEFT JOIN visible_floor f ON f.physical_space_id = p.physical_space_id AND f.id = p.floor_id
WHERE p.is_published AND p.is_available AND NOT p.publication_restricted
  AND (p.floor_id IS NULL OR f.id IS NOT NULL)
  AND (p.footprint IS NOT NULL OR p.location IS NOT NULL);

GRANT SELECT ON navispace.public_space, navispace.public_map_feature TO navispace_runtime;
