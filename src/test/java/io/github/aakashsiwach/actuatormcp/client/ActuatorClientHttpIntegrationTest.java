package io.github.aakashsiwach.actuatormcp.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.aakashsiwach.actuatormcp.config.ActuatorMcpProperties;
import io.github.aakashsiwach.actuatormcp.config.ActuatorMcpProperties.Target;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * Exercises the production RestClient adapter over a real loopback HTTP socket.
 * This is a deterministic local integration test, not a live external deployment.
 */
class ActuatorClientHttpIntegrationTest {

    private HttpServer server;
    private ActuatorClient client;
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> requestMethod = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/actuator", this::handleActuator);
        server.start();

        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/actuator";
        ActuatorMcpProperties properties = new ActuatorMcpProperties(
                List.of(new Target("integration", baseUrl, null, null, "integration-token")),
                false,
                Duration.ofSeconds(3),
                20000);
        client = new ActuatorClient(properties, RestClient.builder(), new ObjectMapper());
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void performsAuthenticatedActuatorGetAgainstRealHttpServer() {
        var health = client.get("integration", "/health");

        assertThat(health.path("status").asText()).isEqualTo("UP");
        assertThat(authorization.get()).isEqualTo("Bearer integration-token");
        assertThat(requestMethod.get()).isEqualTo("GET");
    }

    @Test
    void rejectsUnauthorizedTargetWithoutLeakingUpstreamBody() {
        server.removeContext("/actuator");
        server.createContext("/actuator", exchange -> respond(
                exchange, 401, "{\"message\":\"upstream-secret-detail\"}"));

        assertThatThrownBy(() -> client.get("integration", "/health"))
                .isInstanceOf(ActuatorException.class)
                .hasMessageContaining("HTTP 401")
                .hasMessageNotContaining("upstream-secret-detail")
                .hasMessageNotContaining("integration-token");
    }

    @Test
    void postsOnlyWhenClientPostIsExplicitlyInvoked() {
        client.post("integration", "/loggers/com.example", java.util.Map.of("configuredLevel", "DEBUG"));

        assertThat(requestMethod.get()).isEqualTo("POST");
        assertThat(requestBody.get()).contains("\"configuredLevel\":\"DEBUG\"");
        assertThat(authorization.get()).isEqualTo("Bearer integration-token");
    }

    private void handleActuator(HttpExchange exchange) throws IOException {
        authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        requestMethod.set(exchange.getRequestMethod());
        requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));

        if ("/actuator/health".equals(exchange.getRequestURI().getPath())) {
            respond(exchange, 200, "{\"status\":\"UP\"}");
            return;
        }
        if ("/actuator/loggers/com.example".equals(exchange.getRequestURI().getPath())) {
            respond(exchange, 200, "");
            return;
        }
        respond(exchange, 404, "{\"error\":\"not found\"}");
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        if (status != 204) {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
        }
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
