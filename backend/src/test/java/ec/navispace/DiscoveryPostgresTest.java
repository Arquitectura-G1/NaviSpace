package ec.navispace;

import ec.navispace.application.discovery.PublicDiscovery;
import ec.navispace.infrastructure.discovery.SpatialDiscoveryReader;
import ec.navispace.modules.spatial.infrastructure.PostgisSpatialReader;
import java.math.BigInteger;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "NAVI_DISCOVERY_TEST_URL", matches = ".+")
class DiscoveryPostgresTest {
    @Test
    void readerScopesResultsAndCountsAsRuntime() {
        var source = new DriverManagerDataSource(System.getenv("NAVI_DISCOVERY_TEST_URL"),
                "navispace_runtime", System.getenv("NAVI_TEST_DB_PASSWORD"));
        var jdbc = JdbcClient.create(source);
        assertThat(jdbc.sql("SELECT current_database()").query(String.class).single())
                .isEqualTo("navispace_discovery_test");
        var discovery = new PublicDiscovery(new SpatialDiscoveryReader(new PostgisSpatialReader(jdbc)));
        var first = new UUID(0, 1);
        var other = new UUID(0, 2);
        var entry = discovery.points(first, null, BigInteger.ZERO, 20).orElseThrow();
        assertThat(entry.page().totalElements()).isOne();
        assertThat(entry.items().getFirst().location().coordinates()).containsExactly(-78.5, -0.2);
        assertThat(discovery.resolve(other, entry.items().getFirst().id())).isEmpty();
        var page = discovery.search(first, "hidraulica", "laboratorio", "PLACE",
                BigInteger.ZERO, 1).orElseThrow();
        assertThat(page.page().totalElements()).isOne();
        assertThat(page.items().getFirst().placeId().getLeastSignificantBits()).isOne();
        assertThat(page.items().getFirst().navigable()).isFalse();
        var second = discovery.search(other, "HIDRÁULICA", null, "PLACE",
                BigInteger.ZERO, 20).orElseThrow();
        assertThat(second.items()).hasSize(1);
        assertThat(second.items().getFirst().placeId().getLeastSignificantBits()).isEqualTo(2);
        assertThat(second.items().getFirst().id()).isNotEqualTo(page.items().getFirst().id());
        var empty = discovery.search(new UUID(0, 3), "Hidraulica", null, "PLACE",
                BigInteger.ZERO, 20).orElseThrow();
        assertThat(empty.items()).isEmpty();
        assertThat(empty.page().totalElements()).isZero();
        assertThat(empty.page().totalPages()).isZero();
        assertThat(discovery.search(new UUID(0, 4), "Hidraulica", null, "PLACE",
                BigInteger.ZERO, 20)).isEmpty();
        assertThat(discovery.points(new UUID(0, 3), null, BigInteger.ZERO, 20).orElseThrow().items()).isEmpty();
        assertThat(discovery.points(new UUID(0, 4), null, BigInteger.ZERO, 20)).isEmpty();
        assertThat(discovery.search(other, "%' OR 1=1", null, null, BigInteger.ZERO, 20)
                .orElseThrow().items()).isEmpty();
    }
}
