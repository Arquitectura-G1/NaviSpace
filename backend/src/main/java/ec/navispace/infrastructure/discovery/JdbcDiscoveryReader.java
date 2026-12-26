package ec.navispace.infrastructure.discovery;

import ec.navispace.application.discovery.PublicDiscovery.Point;
import ec.navispace.application.discovery.PublicDiscovery.PointSummary;
import ec.navispace.application.discovery.PublicDiscovery.Reader;
import ec.navispace.application.discovery.PublicDiscovery.SearchItem;
import ec.navispace.domain.discovery.SearchCriteria.Kind;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Read only public projections. A missing projection must never trigger a base-table fallback. */
public final class JdbcDiscoveryReader implements Reader {
    private final JdbcClient jdbc;

    public JdbcDiscoveryReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<List<PointSummary>> selectablePoints(UUID spaceId) {
        return read(spaceId, """
                SELECT p.id, p.name, p.longitude, p.latitude, p.floor_id, p.place_id
                FROM navispace.public_space s
                LEFT JOIN navispace.public_selectable_point p ON p.physical_space_id = s.id
                WHERE s.id = :space
                """, (row, index) -> new PointSummary(row.getObject("id", UUID.class), row.getString("name"),
                        location(row), row.getObject("floor_id", UUID.class), row.getObject("place_id", UUID.class)));
    }

    @Override
    public Optional<List<SearchItem>> publishedCatalog(UUID spaceId) {
        return read(spaceId, """
                SELECT c.kind, c.id, c.name, c.code, c.category, c.place_id, c.floor_id,
                       c.navigable, c.longitude, c.latitude
                FROM navispace.public_space s
                LEFT JOIN navispace.public_search_item c ON c.physical_space_id = s.id
                WHERE s.id = :space
                """, (row, index) -> new SearchItem(Kind.valueOf(row.getString("kind")),
                        row.getObject("id", UUID.class), row.getString("name"), row.getString("code"),
                        row.getString("category"), row.getObject("place_id", UUID.class),
                        row.getObject("floor_id", UUID.class), row.getObject("navigable", Boolean.class), location(row)));
    }

    private static Point location(ResultSet row) throws SQLException {
        Double x = row.getObject("longitude", Double.class);
        Double y = row.getObject("latitude", Double.class);
        if (x == null && y == null) return null;
        if (x == null || y == null) throw new SQLException("Incomplete public coordinates");
        return new Point("Point", List.of(x, y));
    }

    private <T> Optional<List<T>> read(UUID spaceId, String sql, RowMapper<T> mapper) {
        // One snapshot distinguishes a hidden space from a visible space without matches.
        return jdbc.sql(sql).param("space", spaceId).query(rows -> {
            if (!rows.next()) return Optional.empty();
            List<T> items = new ArrayList<>();
            do {
                if (rows.getObject("id") != null) items.add(mapper.mapRow(rows, items.size()));
            } while (rows.next());
            return Optional.of(List.copyOf(items));
        });
    }
}
