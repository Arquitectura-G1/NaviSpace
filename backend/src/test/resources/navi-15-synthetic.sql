-- Test-only identifiers and measurements. Run inside the isolated routing fixture transaction.
INSERT INTO navispace.organization (id, name) VALUES
    ('15000000-0000-4000-8000-000000000001', 'Routing test'), ('15000000-0000-4000-8000-000000000002', 'Other institution');

INSERT INTO navispace.physical_space (id, organization_id, name, is_published, is_available) VALUES
    ('15000000-0000-4000-8000-000000000011', '15000000-0000-4000-8000-000000000001', 'Routing', true, true),
    ('15000000-0000-4000-8000-000000000012', '15000000-0000-4000-8000-000000000002', 'Other network', true, true),
    ('15000000-0000-4000-8000-000000000013', '15000000-0000-4000-8000-000000000001', 'Hidden', false, true);

INSERT INTO navispace.place (id, organization_id, physical_space_id, name, place_type,
    verification_status, is_published, is_available, navigation_enabled) VALUES
    ('15000000-0000-4000-8000-000000000021', '15000000-0000-4000-8000-000000000001', '15000000-0000-4000-8000-000000000011', 'Destination', 'OUTDOOR', 'VERIFIED', true, true, true),
    ('15000000-0000-4000-8000-000000000022', '15000000-0000-4000-8000-000000000001', '15000000-0000-4000-8000-000000000011', 'Return', 'OUTDOOR', 'VERIFIED', true, true, true),
    ('15000000-0000-4000-8000-000000000023', '15000000-0000-4000-8000-000000000001', '15000000-0000-4000-8000-000000000011', 'Disconnected', 'OUTDOOR', 'VERIFIED', true, true, true),
    ('15000000-0000-4000-8000-000000000024', '15000000-0000-4000-8000-000000000002', '15000000-0000-4000-8000-000000000012', 'Other destination', 'OUTDOOR', 'VERIFIED', true, true, true),
    ('15000000-0000-4000-8000-000000000025', '15000000-0000-4000-8000-000000000001', '15000000-0000-4000-8000-000000000011', 'Closed', 'OUTDOOR', 'VERIFIED', true, false, false);

INSERT INTO navispace.navigation_point (id, physical_space_id, place_id, name, point_role,
    location, verification_status, is_published, is_available, publication_restricted)
SELECT ('15000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid,
       CASE WHEN n = 38 THEN '15000000-0000-4000-8000-000000000012' ELSE '15000000-0000-4000-8000-000000000011' END::uuid,
       destination::uuid, label, CASE WHEN destination IS NULL THEN 'JUNCTION' ELSE 'ACCESS' END,
       public.ST_SetSRID(public.ST_Point(x, y), 4326), 'VERIFIED', true, n <> 37, n = 36
FROM (VALUES
    (31, 'A', '15000000-0000-4000-8000-000000000022', 0, 0), (32, 'B', NULL, 0.001, 0), (33, 'C', NULL, 0, 0.001),
    (34, 'D', '15000000-0000-4000-8000-000000000021', 0.001, 0.001), (35, 'E', '15000000-0000-4000-8000-000000000023', 0.002, 0.001),
    (36, 'Private', NULL, 0.003, 0), (37, 'Unavailable', NULL, 0, 0),
    (38, 'Foreign', '15000000-0000-4000-8000-000000000024', 0, 0), (39, 'Closed access', '15000000-0000-4000-8000-000000000025', 0, 0),
    (40, 'Second access', '15000000-0000-4000-8000-000000000021', 0.002, 0.002)
) AS fixture(n, label, destination, x, y);

INSERT INTO navispace.navigation_segment (id, physical_space_id, from_point_id, to_point_id,
    geometry, length_m, length_method, direction, connection_type, navigation_enabled,
    transitability_verified, verification_status, is_published, is_available, navigation_restricted)
SELECT edge::uuid, a.physical_space_id, a.id, b.id, public.ST_MakeLine(a.location, b.location),
       meters, 'TEST', direction, kind, eligible, eligible, CASE WHEN eligible THEN 'VERIFIED' ELSE 'UNVERIFIED' END,
       true, true, NOT eligible
FROM (VALUES
    ('15000000-0000-4000-8000-000000000041', 'A', 'B', 20, 'FORWARD', 'PATH', true),
    ('15000000-0000-4000-8000-000000000042', 'B', 'D', 30, 'FORWARD', 'STAIRS', true),
    ('15000000-0000-4000-8000-000000000043', 'C', 'A', 35, 'BIDIRECTIONAL', 'PATH', true),
    ('15000000-0000-4000-8000-000000000044', 'C', 'D', 25, 'BIDIRECTIONAL', 'RAMP', true),
    ('15000000-0000-4000-8000-000000000045', 'A', 'Second access', 70.001, 'FORWARD', NULL, true),
    ('15000000-0000-4000-8000-000000000046', 'A', 'D', 1, 'FORWARD', 'PATH', false),
    ('15000000-0000-4000-8000-000000000047', 'A', 'Private', 1, 'FORWARD', 'PATH', true)
) AS fixture(edge, start_name, end_name, meters, direction, kind, eligible)
JOIN navispace.navigation_point a ON a.physical_space_id = '15000000-0000-4000-8000-000000000011' AND a.name = start_name
JOIN navispace.navigation_point b ON b.physical_space_id = a.physical_space_id AND b.name = end_name;

INSERT INTO navispace.segment_mobility (segment_id, mobility_code, compatibility_status, evidence_ref, verified_at)
VALUES ('15000000-0000-4000-8000-000000000041', 'STEP_FREE', 'UNKNOWN', NULL, NULL),
       ('15000000-0000-4000-8000-000000000042', 'STEP_FREE', 'INCOMPATIBLE', NULL, NULL),
       ('15000000-0000-4000-8000-000000000043', 'STEP_FREE', 'COMPATIBLE', 'synthetic-test-only', DATE '2026-01-01'),
       ('15000000-0000-4000-8000-000000000044', 'STEP_FREE', 'COMPATIBLE', 'synthetic-test-only', DATE '2026-01-01');
