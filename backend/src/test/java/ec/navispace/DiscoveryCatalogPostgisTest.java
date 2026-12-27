package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@EnabledIfEnvironmentVariable(named = "NAVI_TEST_JDBC_URL", matches = ".+")
@EnabledIfEnvironmentVariable(named = "NAVI_TEST_MIGRATOR_PASSWORD_FILE", matches = ".+")
class DiscoveryCatalogPostgisTest {
    private static final String URL = System.getenv("NAVI_TEST_JDBC_URL");
    private Connection connection;
    private JdbcClient db;

    @BeforeEach
    void startFixture() throws Exception {
        String password = Files.readString(Path.of(System.getenv("NAVI_TEST_MIGRATOR_PASSWORD_FILE"))).stripTrailing();
        connection = DriverManager.getConnection(URL, "navispace_migrator", password);
        connection.setAutoCommit(false);
        db = JdbcClient.create(new SingleConnectionDataSource(connection, true));
        assertThat(db.sql("SELECT current_setting('navispace.routing_fixture', true)")
                .query(String.class).optional()).contains("disposable");
        db.sql("SET LOCAL ROLE navispace_owner").update();
        var fixture = new ResourceDatabasePopulator(new ClassPathResource("navi-26-synthetic.sql"));
        fixture.setSqlScriptEncoding("UTF-8");
        fixture.populate(connection);
    }

    @AfterEach
    void discardFixture() throws SQLException {
        if (connection != null) {
            try (var fixture = connection) {
                fixture.rollback();
            }
        }
    }

    @Test
    void runtimeReadsOnlyThePublicContract() {
        var runtime = JdbcClient.create(new DriverManagerDataSource(URL, "navispace_runtime",
                System.getenv("NAVI_TEST_DB_PASSWORD")));
        assertThat(runtime.sql("""
                SELECT column_name || ':' || data_type FROM information_schema.columns
                WHERE table_schema = 'navispace' AND table_name = 'public_search_item' ORDER BY ordinal_position
                """).query(String.class).list()).containsExactly("physical_space_id:uuid", "kind:text", "id:uuid",
                "name:text", "code:text", "category:text", "place_id:uuid", "floor_id:uuid", "navigable:boolean",
                "longitude:double precision", "latitude:double precision");
        assertThat(runtime.sql("SELECT count(*) FROM navispace.public_search_item WHERE kind = 'SERVICE'")
                .query(Long.class).single()).isZero();
        for (String table : List.of("place_category", "place", "visible_place", "navigation_point")) {
            assertThatThrownBy(() -> runtime.sql("SELECT count(*) FROM navispace." + table).query(Long.class).single())
                    .isInstanceOf(DataAccessException.class).rootCause()
                    .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("42501"));
        }
        assertThat(runtime.sql("""
                SELECT has_table_privilege('navispace.public_search_item', 'INSERT,UPDATE,DELETE')
                """).query(Boolean.class).single()).isFalse();
    }

    @Test
    void onlyValidatedCategoriesWithinTheRequestedSpaceAreVisible() {
        assertThat(items(11)).containsExactly(id(21), id(22), id(23), id(30));
        assertThat(items(12)).isEmpty();
        assertThat(items(13)).containsExactly(id(28));
        assertThat(items(14)).isEmpty();
        db.sql("""
                UPDATE navispace.place_category SET validation_status = :state, validated_at = NULL
                WHERE place_id = :id
                """).param("state", "PENDING").param("id", id(21)).update();
        db.sql("UPDATE navispace.place_category SET validation_status = 'REJECTED', validated_at = NULL WHERE place_id = :id")
                .param("id", id(22)).update();
        assertThat(items(11)).containsExactly(id(23), id(30));
    }

    @Test
    void publicPlaceAndAccessHaveDistinctIdentitiesAndPreserveCoordinates() {
        assertThat(db.sql("""
                SELECT s.id = s.place_id AND a.place_id = s.id AND a.id <> s.id AND s.kind = 'PLACE'
                    AND s.name = 'Laboratorio de Hidráulica' AND s.category = 'Laboratorio'
                    AND s.code = 'TEST-H' AND s.floor_id IS NULL
                    AND s.longitude = -78.5 AND s.latitude = -0.2 AND s.navigable
                FROM navispace.public_search_item s JOIN navispace.public_selectable_point a
                    ON a.physical_space_id = s.physical_space_id AND a.place_id = s.place_id
                WHERE a.id = :point
                """).param("point", id(31)).query(Boolean.class).single()).isTrue();
        assertThat(db.sql("""
                SELECT id FROM navispace.public_search_item WHERE physical_space_id = :space
                    AND NOT navigable AND longitude IS NULL AND latitude IS NULL AND code IS NULL
                """).param("space", id(11)).query(UUID.class).list()).containsExactlyInAnyOrder(id(22), id(23), id(30));
        db.sql("UPDATE navispace.navigation_point SET publication_restricted = true WHERE id = :point")
                .param("point", id(31)).update();
        assertThat(db.sql("SELECT navigable FROM navispace.public_search_item WHERE id = :place")
                .param("place", id(21)).query(Boolean.class).single()).isFalse();
    }

    @Test
    void floorAndBuildingVisibilityAreInherited() {
        db.sql("UPDATE navispace.navigation_point SET floor_id = :floor WHERE id = :point")
                .param("floor", id(52)).param("point", id(35)).update();
        assertThat(db.sql("SELECT navigable FROM navispace.public_search_item WHERE floor_id = :floor")
                .param("floor", id(52)).query(Boolean.class).single()).isTrue();
        db.sql("UPDATE navispace.floor SET is_available = false WHERE id = :floor").param("floor", id(52)).update();
        assertThat(items(11)).doesNotContain(id(30));
        db.sql("UPDATE navispace.floor SET is_available = true WHERE id = :floor").param("floor", id(52)).update();
        db.sql("UPDATE navispace.building SET publication_restricted = true WHERE id = :building")
                .param("building", id(51)).update();
        assertThat(items(11)).doesNotContain(id(30));
    }

    @Test
    void rejectsMismatchedOrganizationAndSpace() throws SQLException {
        reject("organization_id", id(2), "23503");
        reject("physical_space_id", id(12), "23503");
    }

    @Test
    void requiresAnExplicitCategorySourceAndValidation() throws SQLException {
        for (String value : List.of("", "   ", "\t", "a\nb", "x".repeat(81))) {
            reject("category", value, "23514");
        }
        reject("directory_reference", "   ", "23514");
        reject("validation_status", "UNKNOWN", "23514");
        reject("validated_at", null, "23514");
        String boundary = "á".repeat(80);
        db.sql("UPDATE navispace.place_category SET category = :value WHERE place_id = :id")
                .param("value", boundary).param("id", id(21)).update();
        assertThat(db.sql("SELECT category FROM navispace.public_search_item WHERE id = :id")
                .param("id", id(21)).query(String.class).single()).isEqualTo(boundary);
    }

    private void reject(String column, Object value, String state) throws SQLException {
        var savepoint = connection.setSavepoint();
        assertThatThrownBy(() -> db.sql("UPDATE navispace.place_category SET " + column + " = :value WHERE place_id = :id")
                .param("value", value).param("id", id(21)).update())
                .isInstanceOf(DataAccessException.class).rootCause()
                .isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo(state));
        connection.rollback(savepoint);
    }

    private List<UUID> items(int space) {
        return db.sql("SELECT id FROM navispace.public_search_item WHERE physical_space_id = :space ORDER BY id")
                .param("space", id(space)).query(UUID.class).list();
    }

    private static UUID id(int suffix) {
        return UUID.fromString("26000000-0000-4000-8000-%012d".formatted(suffix));
    }
}
