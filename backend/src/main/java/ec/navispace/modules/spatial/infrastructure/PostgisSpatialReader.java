package ec.navispace.modules.spatial.infrastructure;

import ec.navispace.modules.spatial.api.PublishedNetwork;
import ec.navispace.modules.spatial.api.PublishedNetwork.Compatibility;
import ec.navispace.modules.spatial.api.PublishedNetwork.MobilityRestriction;
import ec.navispace.modules.spatial.api.PublishedNetwork.Place;
import ec.navispace.modules.spatial.api.PublishedNetwork.Point;
import ec.navispace.modules.spatial.api.PublishedNetwork.Position;
import ec.navispace.modules.spatial.api.PublishedNetwork.Segment;
import ec.navispace.modules.spatial.api.SpatialReader;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Reads only the published views and functions, never the base tables. */
public final class PostgisSpatialReader implements SpatialReader {
    private final JdbcClient jdbc;

    public PostgisSpatialReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<PublishedNetwork> network(UUID spaceId) {
        return jdbc.sql("SELECT * FROM navispace.navigation_graph(:space)").param("space", spaceId).query(rows -> {
            UUID organizationId = null;
            List<Point> points = new ArrayList<>();
            List<Place> places = new ArrayList<>();
            List<Segment> segments = new ArrayList<>();
            while (rows.next()) {
                organizationId = uuid(rows, "organization_id");
                switch (rows.getString("kind")) {
                    case "SPACE" -> { }
                    case "POINT" -> points.add(new Point(uuid(rows, "id"), uuid(rows, "floor_id"),
                        uuid(rows, "place_id"), coordinates(rows).getFirst()));
                    case "PLACE" -> places.add(new Place(uuid(rows, "id"), uuid(rows, "floor_id"),
                        rows.getBoolean("enabled")));
                    case "SEGMENT" -> segments.add(segment(rows));
                    default -> throw new SQLException("Unknown network record");
                }
            }
            return organizationId == null ? Optional.empty()
                : Optional.of(new PublishedNetwork(organizationId, spaceId, points, places, segments));
        });
    }

    @Override
    public Optional<List<PublishedPoint>> selectablePoints(UUID spaceId) {
        return list(spaceId, """
                SELECT p.id, p.name, p.longitude, p.latitude, p.floor_id, p.place_id
                FROM navispace.public_space s
                LEFT JOIN navispace.public_selectable_point p ON p.physical_space_id = s.id
                WHERE s.id = :space
                """, (row, index) -> new PublishedPoint(uuid(row, "id"), row.getString("name"), location(row),
            uuid(row, "floor_id"), uuid(row, "place_id")));
    }

    @Override
    public Optional<List<PublishedPlace>> searchablePlaces(UUID spaceId) {
        return list(spaceId, """
                SELECT c.id, c.name, c.code, c.category, c.floor_id, c.navigable, c.longitude, c.latitude
                FROM navispace.public_space s
                LEFT JOIN navispace.public_search_item c ON c.physical_space_id = s.id AND c.kind = 'PLACE'
                WHERE s.id = :space
                """, (row, index) -> new PublishedPlace(uuid(row, "id"), row.getString("name"), row.getString("code"),
            row.getString("category"), uuid(row, "floor_id"), row.getBoolean("navigable"), location(row)));
    }

    /** No rows means a hidden space. One row without id means a public space without results. */
    private <T> Optional<List<T>> list(UUID spaceId, String sql, RowMapper<T> mapper) {
        return jdbc.sql(sql).param("space", spaceId).query(rows -> {
            if (!rows.next()) return Optional.empty();
            List<T> items = new ArrayList<>();
            do {
                if (rows.getObject("id") != null) items.add(mapper.mapRow(rows, items.size()));
            } while (rows.next());
            return Optional.of(List.copyOf(items));
        });
    }

    private static Segment segment(ResultSet row) throws SQLException {
        String compatibility = row.getString("compatibility");
        List<MobilityRestriction> restrictions = compatibility == null ? List.of()
            : List.of(new MobilityRestriction("STEP_FREE", Compatibility.valueOf(compatibility),
            row.getBoolean("has_evidence"), row.getObject("verified_at", LocalDate.class)));
        return new Segment(uuid(row, "id"), uuid(row, "from_id"), uuid(row, "to_id"),
            "BIDIRECTIONAL".equals(row.getString("direction")), row.getString("connection_type"),
            row.getLong("length_mm"), coordinates(row), restrictions);
    }

    private static List<Position> coordinates(ResultSet row) throws SQLException {
        List<Position> positions = new ArrayList<>();
        for (Object pair : (Object[]) row.getArray("coordinates").getArray()) {
            Double[] xy = (Double[]) pair;
            positions.add(new Position(xy[0], xy[1]));
        }
        return positions;
    }

    /** A place can be published without a location. */
    private static Position location(ResultSet row) throws SQLException {
        Double longitude = row.getObject("longitude", Double.class);
        Double latitude = row.getObject("latitude", Double.class);
        return longitude == null || latitude == null ? null : new Position(longitude, latitude);
    }

    private static UUID uuid(ResultSet row, String column) throws SQLException {
        return row.getObject(column, UUID.class);
    }
}
