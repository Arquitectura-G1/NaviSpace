package ec.navispace.cu02;

import static ec.navispace.cu02.Cu02ComparisonTest.id;

import ec.navispace.cu02.Scenario.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Independent synthetic graph in local planar metres. No pilot tables or DDL. */
record PostgisFixtureNetwork(JdbcClient jdbc) implements NetworkReader {
    @Override
    public Snapshot read(UUID space, UUID place) {
        return jdbc.sql("""
                WITH destinations(space_id, place_id, door) AS (
                    VALUES (:campus, :lab, 13), (:campus, :island, 14)
                ), vertices(n, geom) AS (
                    VALUES (10, public.ST_Point(0, 0)), (11, public.ST_Point(12, 0)),
                           (12, public.ST_Point(11.7, sqrt(18*18 - 11.7*11.7))),
                           (13, public.ST_Point(20, 0)), (14, public.ST_Point(42, 0))
                ), arcs(k, src, dst, mobility) AS (
                    VALUES (20, 10, 11, 'INCOMPATIBLE'), (21, 11, 13, 'UNKNOWN'),
                           (22, 10, 12, 'COMPATIBLE'), (23, 12, 13, 'COMPATIBLE')
                )
                SELECT d.door, v.n, a.k, a.dst, a.mobility,
                       round(public.ST_Length(public.ST_MakeLine(v.geom, t.geom)) * 1000) AS mm
                FROM destinations d CROSS JOIN vertices v
                LEFT JOIN arcs a ON a.src = v.n
                LEFT JOIN vertices t ON t.n = a.dst
                WHERE d.space_id = :space AND d.place_id = :place
                ORDER BY a.k DESC
                """).param("campus", id(1)).param("lab", id(2)).param("island", id(3))
                .param("space", space).param("place", place).query(rows -> {
                    var points = new HashSet<UUID>();
                    var edges = new ArrayList<Edge>();
                    if (!rows.next()) return Optional.<Snapshot>empty();
                    var door = id(rows.getLong("door"));
                    do {
                        var from = id(rows.getLong("n"));
                        points.add(from);
                        if (rows.getObject("k") != null) {
                            edges.add(new Edge(id(rows.getLong("k")), from, id(rows.getLong("dst")),
                                    rows.getLong("mm"), true, true, false, false,
                                    Mobility.valueOf(rows.getString("mobility"))));
                        }
                    } while (rows.next());
                    return Optional.of(new Snapshot(points, Set.of(door), edges));
                }).orElse(null);
    }
}
