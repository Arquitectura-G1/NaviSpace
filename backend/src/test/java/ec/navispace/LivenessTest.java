package ec.navispace;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "server.address=127.0.0.1",
    "spring.datasource.url=jdbc:postgresql://127.0.0.1:1/navispace?connectTimeout=1",
    "spring.datasource.hikari.initialization-fail-timeout=-1"
})
class LivenessTest {
    @LocalServerPort
    private int port;

    @Test
    void databaseFailureOnlyTakesDownReadinessAndOverallHealth() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<String> liveness = get(client, "/actuator/health/liveness");
            HttpResponse<String> readiness = get(client, "/actuator/health/readiness");
            HttpResponse<String> health = get(client, "/actuator/health");

            assertThat(liveness.statusCode()).isEqualTo(200);
            assertThat(liveness.body()).isEqualTo("{\"status\":\"UP\"}");
            assertThat(readiness.statusCode()).isEqualTo(503);
            assertThat(readiness.body()).isEqualTo("{\"status\":\"DOWN\"}");
            assertThat(health.statusCode()).isEqualTo(503);
            assertThat(health.body()).contains("\"status\":\"DOWN\"").doesNotContain("\"status\":\"UP\"");
        }
    }

    private HttpResponse<String> get(HttpClient client, String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
