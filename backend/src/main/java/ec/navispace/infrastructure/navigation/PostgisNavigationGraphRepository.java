package ec.navispace.infrastructure.navigation;

import ec.navispace.application.navigation.NavigationGraphRepository;
import ec.navispace.domain.navigation.model.NavigationGraph;
import ec.navispace.domain.navigation.model.NavigationGraph.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class PostgisNavigationGraphRepository implements NavigationGraphRepository {
    private static final Visibility PUBLIC = new Visibility(true, true, false);
    private final JdbcClient jdbc;

    public PostgisNavigationGraphRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<NavigationGraph> findPublicGraph(UUID spaceId) {
        try {
            return jdbc.sql("SELECT * FROM navispace.navigation_graph(:space)")
                    .param("space", spaceId).query(rows -> {
                        return read(rows, spaceId);
                    });
        } catch (DataAccessException failure) {
            throw new Unavailable(failure);
        }
    }

    private static Optional<NavigationGraph> read(ResultSet rows, UUID spaceId) throws SQLException {
        if (!rows.next()) return Optional.empty();
        Scope scope = new Scope(rows.getObject("organization_id", UUID.class), spaceId);
        List<Point> points = new ArrayList<>();
        List<Place> places = new ArrayList<>();
        List<Segment> segments = new ArrayList<>();
        do {
            UUID id = rows.getObject("id", UUID.class);
            UUID floor = rows.getObject("floor_id", UUID.class);
            switch (rows.getString("kind")) {
                case "SPACE" -> {
                    if (!spaceId.equals(id)) throw new SQLException("Unexpected graph scope");
                }
                case "POINT" -> points.add(new Point(id, scope, floor, rows.getObject("place_id", UUID.class),
                        coordinates(rows).getFirst(), PUBLIC));
                case "PLACE" -> places.add(new Place(id, scope, floor, PUBLIC, rows.getBoolean("enabled")));
                case "SEGMENT" -> segments.add(segment(rows, scope, id));
                default -> throw new SQLException("Unknown graph record");
            }
        } while (rows.next());
        return Optional.of(new NavigationGraph(scope, PUBLIC, points, places, segments));
    }

    private static Segment segment(ResultSet row, Scope scope, UUID id) throws SQLException {
        String status = row.getString("compatibility");
        MobilityCondition stepFree = status == null ? null : new MobilityCondition(Compatibility.valueOf(status),
                row.getBoolean("has_evidence"), row.getObject("verified_at", LocalDate.class));
        // Only enabled, transitability-verified segments can leave the database function.
        return new Segment(id, scope, row.getObject("from_id", UUID.class), row.getObject("to_id", UUID.class),
                Direction.valueOf(row.getString("direction")), connection(row.getString("connection_type")),
                row.getLong("length_mm"), coordinates(row), PUBLIC, row.getBoolean("enabled"), true, false, false, stepFree);
    }

    private static ConnectionType connection(String value) {
        for (ConnectionType type : ConnectionType.values()) {
            if (type.name().equals(value)) return type;
        }
        return ConnectionType.OTHER;
    }

    private static List<Position> coordinates(ResultSet row) throws SQLException {
        var array = row.getArray("coordinates");
        try {
            List<Position> positions = new ArrayList<>();
            for (Object pair : (Object[]) array.getArray()) {
                Double[] xy = (Double[]) pair;
                positions.add(new Position(xy[0], xy[1]));
            }
            return positions;
        } finally {
            array.free();
        }
    }
}
