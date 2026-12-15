package io.github.aakashsiwach.actuatormcp.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.aakashsiwach.actuatormcp.client.ActuatorClient;
import io.github.aakashsiwach.actuatormcp.client.ActuatorException;
import io.github.aakashsiwach.actuatormcp.config.ActuatorMcpProperties;
import io.github.aakashsiwach.actuatormcp.config.ActuatorMcpProperties.Target;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ActuatorToolsTest {

    private static final String BASE = "http://localhost:8080/actuator";

    private final ObjectMapper mapper = new ObjectMapper();
    private MockRestServiceServer server;

    private ActuatorTools tools(boolean allowWrites, Target... targets) {
        ActuatorMcpProperties properties =
                new ActuatorMcpProperties(List.of(targets), allowWrites, Duration.ofSeconds(5), 20000);
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new ActuatorTools(new ActuatorClient(properties, builder, mapper), properties, mapper);
    }

    private static Target target(String name) {
        return new Target(name, BASE, null, null, null);
    }

    @Test
    void listTargetsShowsNamesAndWriteFlag() {
        String json = tools(false, target("orders"), target("payments")).listTargets();
        assertThat(json).contains("\"orders\"", "\"payments\"", "\"writesEnabled\":false");
    }

    @Test
    void healthUsesTheOnlyTargetWhenNameIsOmitted() {
        ActuatorTools tools = tools(false, target("orders"));
        server.expect(requestTo(BASE + "/health"))
                .andRespond(withSuccess("{\"status\":\"UP\"}", MediaType.APPLICATION_JSON));

        assertThat(tools.getHealth(null)).isEqualTo("{\"status\":\"UP\"}");
        server.verify();
    }

    @Test
    void unknownTargetIsExplained() {
        ActuatorTools tools = tools(false, target("orders"), target("payments"));
        assertThatThrownBy(() -> tools.getHealth("billing"))
                .isInstanceOf(ActuatorException.class)
                .hasMessageContainingAll("orders", "payments");
    }

    @Test
    void missingEndpointTellsUserHowToExposeIt() {
        ActuatorTools tools = tools(false, target("orders"));
        server.expect(requestTo(BASE + "/threaddump")).andRespond(withResourceNotFound());

        assertThatThrownBy(() -> tools.getThreadSummary("orders", null))
                .hasMessageContaining("management.endpoints.web.exposure.include=threaddump");
    }

    @Test
    void metricsAreFilteredBySubstring() {
        ActuatorTools tools = tools(false, target("orders"));
        server.expect(requestTo(BASE + "/metrics")).andRespond(withSuccess(
                "{\"names\":[\"jvm.memory.used\",\"http.server.requests\",\"hikaricp.connections.active\"]}",
                MediaType.APPLICATION_JSON));

        assertThat(tools.listMetrics("orders", "HIKARI")).isEqualTo("[\"hikaricp.connections.active\"]");
    }

    @Test
    void metricTagsArePassedAsQueryParameters() {
        ActuatorTools tools = tools(false, target("orders"));
        server.expect(requestTo(BASE + "/metrics/http.server.requests?tag=status:500"))
                .andRespond(withSuccess("{\"name\":\"http.server.requests\"}", MediaType.APPLICATION_JSON));

        assertThat(tools.getMetric("orders", "http.server.requests", List.of("status:500")))
                .contains("http.server.requests");
        server.verify();
    }

    @Test
    void beansAreSearchedByNameOrType() {
        ActuatorTools tools = tools(false, target("orders"));
        server.expect(requestTo(BASE + "/beans")).andRespond(withSuccess("""
                {"contexts":{"application":{"beans":{
                  "dataSource":{"scope":"singleton","type":"com.zaxxer.hikari.HikariDataSource","dependencies":[]},
                  "orderService":{"scope":"singleton","type":"com.acme.OrderService","dependencies":["orderRepository"]}
                }}}}""", MediaType.APPLICATION_JSON));

        String json = tools.searchBeans("orders", "hikari");
        assertThat(json).contains("dataSource").doesNotContain("orderService");
    }

    @Test
    void mappingsAreFlattenedAndFiltered() {
        ActuatorTools tools = tools(false, target("orders"));
        server.expect(requestTo(BASE + "/mappings")).andRespond(withSuccess("""
                {"contexts":{"application":{"mappings":{"dispatcherServlets":{"dispatcherServlet":[
                  {"handler":"com.acme.OrderController#list()","predicate":"{GET [/api/orders]}",
                   "details":{"requestMappingConditions":{"methods":["GET"],"patterns":["/api/orders"]}}},
                  {"handler":"com.acme.UserController#list()","predicate":"{GET [/api/users]}",
                   "details":{"requestMappingConditions":{"methods":["GET"],"patterns":["/api/users"]}}}
                ]}}}}}""", MediaType.APPLICATION_JSON));

        String json = tools.getMappings("orders", "/api/orders");
        assertThat(json).contains("OrderController").doesNotContain("UserController");
    }

    @Test
    void setLogLevelIsRefusedUnlessWritesAreAllowed() {
        ActuatorTools tools = tools(false, target("orders"));
        assertThatThrownBy(() -> tools.setLogLevel("orders", "com.acme", "DEBUG"))
                .hasMessageContaining("allow-writes=true");
    }

    @Test
    void setLogLevelPostsAndReturnsTheNewLevel() {
        ActuatorTools tools = tools(true, target("orders"));
        server.expect(requestTo(BASE + "/loggers/com.acme"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"configuredLevel\":\"DEBUG\"}"))
                .andRespond(withSuccess());
        server.expect(requestTo(BASE + "/loggers/com.acme"))
                .andRespond(withSuccess("{\"configuredLevel\":\"DEBUG\",\"effectiveLevel\":\"DEBUG\"}",
                        MediaType.APPLICATION_JSON));

        assertThat(tools.setLogLevel("orders", "com.acme", "debug")).contains("\"effectiveLevel\":\"DEBUG\"");
        server.verify();
    }

    @Test
    void invalidLogLevelIsRejected() {
        ActuatorTools tools = tools(true, target("orders"));
        assertThatThrownBy(() -> tools.setLogLevel("orders", "com.acme", "VERBOSE"))
                .hasMessageContaining("Unknown level");
    }

    @Test
    void tailLogUsesRangeHeaderAndReturnsLastLines() {
        ActuatorTools tools = tools(false, target("orders"));
        server.expect(requestTo(BASE + "/logfile"))
                .andExpect(header("Range", "bytes=-600"))
                .andRespond(withSuccess("line1\nline2\nline3\nline4", MediaType.TEXT_PLAIN));

        assertThat(tools.tailLog("orders", 2)).isEqualTo("line3\nline4");
    }

    @Test
    void basicAuthIsSentWhenConfigured() {
        ActuatorTools tools = tools(false, new Target("secure", BASE, "admin", "secret", null));
        server.expect(requestTo(BASE + "/info"))
                .andExpect(header("Authorization", "Basic YWRtaW46c2VjcmV0"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        tools.getInfo("secure");
        server.verify();
    }

    @Test
    void longResponsesAreTruncated() {
        ActuatorMcpProperties properties =
                new ActuatorMcpProperties(List.of(target("orders")), false, Duration.ofSeconds(5), 30);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer mock = MockRestServiceServer.bindTo(builder).build();
        ActuatorTools tools = new ActuatorTools(new ActuatorClient(properties, builder, mapper), properties, mapper);
        mock.expect(requestTo(BASE + "/info")).andRespond(withSuccess(
                "{\"app\":\"" + "x".repeat(100) + "\"}", MediaType.APPLICATION_JSON));

        assertThat(tools.getInfo("orders")).contains("[truncated");
    }


    @Test
    void metricNameCannotEscapeItsActuatorEndpoint() {
        ActuatorTools tools = tools(false, target("orders"));

        assertThatThrownBy(() -> tools.getMetric("orders", "../../env", List.of()))
                .isInstanceOf(ActuatorException.class)
                .hasMessageContaining("unsupported path characters");
    }

    @Test
    void environmentPropertyCannotInjectAnotherActuatorPath() {
        ActuatorTools tools = tools(false, target("orders"));

        assertThatThrownBy(() -> tools.getEnvProperty("orders", "../health"))
                .isInstanceOf(ActuatorException.class)
                .hasMessageContaining("unsupported path characters");
    }

    @Test
    void loggerNameCannotEscapeTheLoggerEndpoint() {
        ActuatorTools tools = tools(true, target("orders"));

        assertThatThrownBy(() -> tools.setLogLevel("orders", "../env", "DEBUG"))
                .isInstanceOf(ActuatorException.class)
                .hasMessageContaining("unsupported path characters");
    }
}
