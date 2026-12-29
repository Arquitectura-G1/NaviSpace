package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;

import ec.navispace.modules.spatial.api.PublishedNetwork;
import ec.navispace.modules.spatial.api.PublishedNetwork.Compatibility;
import ec.navispace.modules.spatial.api.PublishedNetwork.MobilityRestriction;
import ec.navispace.modules.spatial.api.PublishedNetwork.Point;
import ec.navispace.modules.spatial.api.PublishedNetwork.Position;
import ec.navispace.modules.spatial.api.PublishedNetwork.Segment;
import ec.navispace.modules.spatial.api.SpatialReader;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPlace;
import ec.navispace.modules.spatial.api.SpatialReader.PublishedPoint;
import ec.navispace.modules.spatial.infrastructure.PostgisSpatialReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** Every test runs in a transaction that is always rolled back. */
@EnabledIfEnvironmentVariable(named = "NAVI_TEST_JDBC_URL", matches = ".+")
@EnabledIfEnvironmentVariable(named = "NAVI_TEST_MIGRATOR_PASSWORD_FILE", matches = ".+")
class SpatialReaderPostgisTest {
    private static final String URL = System.getenv("NAVI_TEST_JDBC_URL");
    private Connection connection;
    private JdbcClient db;
    private SpatialReader reader;

    @BeforeEach
    void startFixture() throws Exception {
        String password = Files.readString(Path.of(System.getenv("NAVI_TEST_MIGRATOR_PASSWORD_FILE"))).stripTrailing();
        connection = DriverManager.getConnection(URL, "navispace_migrator", password);
        connection.setAutoCommit(false);
        db = JdbcClient.create(new SingleConnectionDataSource(connection, true));
        assertThat(db.sql("SELECT current_setting('navispace.routing_fixture', true)")
            .query(String.class).optional()).contains("disposable");
        db.sql("SET LOCAL ROLE navispace_owner").update();
        new ResourceDatabasePopulator(new ClassPathResource("navi-15-synthetic.sql")).populate(connection);
        reader = new PostgisSpatialReader(db);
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
    void networkContainsOnlyPublishedAndVerifiedData() {
        PublishedNetwork network = reader.network(id(11)).orElseThrow();
        assertThat(network.organizationId()).isEqualTo(id(1));
        assertThat(network.points()).extracting(Point::id)
            .containsExactlyInAnyOrder(id(31), id(32), id(33), id(34), id(35), id(40));
        assertThat(network.segments()).extracting(Segment::id)
            .containsExactlyInAnyOrder(id(41), id(42), id(43), id(44), id(45));
    }

    @Test
    void segmentsKeepDirectionLengthAndRestrictions() {
        Segment stairs = segment(42);
        assertThat(stairs.bidirectional()).isFalse();
        assertThat(stairs.connectionType()).isEqualTo("STAIRS");
        assertThat(stairs.lengthMillimeters()).isEqualTo(30_000);
        assertThat(stairs.geometry()).containsExactly(new Position(0.001, 0), new Position(0.001, 0.001));
        assertThat(stairs.restrictions()).containsExactly(
            new MobilityRestriction("STEP_FREE", Compatibility.INCOMPATIBLE, false, null));

        Segment ramp = segment(44);
        assertThat(ramp.bidirectional()).isTrue();
        assertThat(ramp.restrictions()).containsExactly(
            new MobilityRestriction("STEP_FREE", Compatibility.COMPATIBLE, true, LocalDate.of(2026, 1, 1)));
        assertThat(segment(45).restrictions()).isEmpty();
    }

    @Test
    void placesAndPointsArePublished() {
        db.sql("""
                INSERT INTO navispace.place_category (place_id, organization_id, physical_space_id, category,
                    directory_reference, validation_status, validated_at)
                VALUES (:place, :organization, :space, 'Test', 'Synthetic directory', 'VALIDATED', now())
                """).param("place", id(21)).param("organization", id(1)).param("space", id(11)).update();
        assertThat(reader.searchablePlaces(id(11)).orElseThrow()).containsExactly(
            new PublishedPlace(id(21), "Destination", null, "Test", null, true, null));
        assertThat(reader.selectablePoints(id(11)).orElseThrow()).hasSize(6).contains(
            new PublishedPoint(id(34), "D", new Position(0.001, 0.001), null, id(21)));
        assertThat(reader.searchablePlaces(id(12)).orElseThrow()).isEmpty();
    }

    @Test
    void hiddenAndUnknownSpacesReturnNothing() {
        for (UUID space : List.of(id(13), id(99))) {
            assertThat(reader.network(space)).isEmpty();
            assertThat(reader.selectablePoints(space)).isEmpty();
            assertThat(reader.searchablePlaces(space)).isEmpty();
        }
    }

    @Test
    void applicationRoleCanReadTheContract() {
        var runtime = new PostgisSpatialReader(JdbcClient.create(new DriverManagerDataSource(URL, "navispace_runtime",
            System.getenv("NAVI_TEST_DB_PASSWORD"))));
        assertThat(runtime.network(id(99))).isEmpty();
        assertThat(runtime.selectablePoints(id(99))).isEmpty();
        assertThat(runtime.searchablePlaces(id(99))).isEmpty();
    }

    @Test
    void registeringANewRestrictionDoesNotAffectOtherModules() {
        List<Segment> before = reader.network(id(11)).orElseThrow().segments();
        db.sql("""
                INSERT INTO navispace.segment_mobility (segment_id, mobility_code, compatibility_status)
                VALUES (:segment, 'WIDE_PATH', 'UNKNOWN')
                """).param("segment", id(44)).update();
        assertThat(reader.network(id(11)).orElseThrow().segments())
            .containsExactlyInAnyOrderElementsOf(before);
    }

    private Segment segment(int suffix) {
        return reader.network(id(11)).orElseThrow().segments().stream()
            .filter(segment -> segment.id().equals(id(suffix))).findFirst().orElseThrow();
    }

    private static UUID id(int suffix) {
        return UUID.fromString("15000000-0000-4000-8000-" + "%012d".formatted(suffix));
    }
}
