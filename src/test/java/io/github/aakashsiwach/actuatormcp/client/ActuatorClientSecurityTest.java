package io.github.aakashsiwach.actuatormcp.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.aakashsiwach.actuatormcp.config.ActuatorMcpProperties;
import io.github.aakashsiwach.actuatormcp.config.ActuatorMcpProperties.Target;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ActuatorClientSecurityTest {

    private static final String BASE = "http://localhost:8080/actuator";

    private ActuatorClient client(Target target, MockRestServiceServer[] serverRef) {
        ActuatorMcpProperties properties =
                new ActuatorMcpProperties(List.of(target), false, Duration.ofSeconds(5), 20000);
        RestClient.Builder builder = RestClient.builder();
        serverRef[0] = MockRestServiceServer.bindTo(builder).build();
        return new ActuatorClient(properties, builder, new ObjectMapper());
    }

    @Test
    void bearerTokenTakesPrecedenceOverBasicCredentials() {
        MockRestServiceServer[] server = new MockRestServiceServer[1];
        ActuatorClient client = client(
                new Target("secure", BASE, "legacy-user", "legacy-password", "short-lived-token"), server);

        server[0].expect(requestTo(BASE + "/health"))
                .andExpect(header("Authorization", "Bearer short-lived-token"))
                .andRespond(withSuccess("{\"status\":\"UP\"}", MediaType.APPLICATION_JSON));

        assertThat(client.get("secure", "/health").path("status").asText()).isEqualTo("UP");
        server[0].verify();
    }

    @Test
    void unauthorizedResponseDoesNotExposeResponseBodyOrConfiguredCredentials() {
        MockRestServiceServer[] server = new MockRestServiceServer[1];
        ActuatorClient client = client(
                new Target("secure", BASE, "sensitive-user", "sensitive-password", null), server);

        server[0].expect(requestTo(BASE + "/info"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"sensitive upstream diagnostic\"}"));

        assertThatThrownBy(() -> client.get("secure", "/info"))
                .isInstanceOf(ActuatorException.class)
                .hasMessageContaining("HTTP 401")
                .hasMessageNotContaining("sensitive upstream diagnostic")
                .hasMessageNotContaining("sensitive-password")
                .hasMessageNotContaining("sensitive-user");
        server[0].verify();
    }

    @Test
    void forbiddenResponseUsesActionableButSanitizedMessage() {
        MockRestServiceServer[] server = new MockRestServiceServer[1];
        ActuatorClient client = client(new Target("restricted", BASE, null, null, "token-value"), server);

        server[0].expect(requestTo(BASE + "/env"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).body("private upstream response"));

        assertThatThrownBy(() -> client.get("restricted", "/env"))
                .isInstanceOf(ActuatorException.class)
                .hasMessageContaining("HTTP 403")
                .hasMessageNotContaining("private upstream response")
                .hasMessageNotContaining("token-value");
        server[0].verify();
    }
}
