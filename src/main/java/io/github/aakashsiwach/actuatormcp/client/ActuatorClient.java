package io.github.aakashsiwach.actuatormcp.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.aakashsiwach.actuatormcp.config.ActuatorMcpProperties;
import io.github.aakashsiwach.actuatormcp.config.ActuatorMcpProperties.Target;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

/**
 * Thin HTTP client for the Actuator endpoints of one or more configured targets.
 */
public class ActuatorClient {

    private final Map<String, RestClient> clients = new LinkedHashMap<>();
    private final ObjectMapper objectMapper;

    public ActuatorClient(ActuatorMcpProperties properties, RestClient.Builder builder, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        for (Target target : properties.targets()) {
            if (!StringUtils.hasText(target.name()) || !StringUtils.hasText(target.baseUrl())) {
                throw new IllegalArgumentException("Every actuator-mcp target needs a name and a base-url");
            }
            clients.put(target.name(), builder.clone()
                    .baseUrl(stripTrailingSlash(target.baseUrl()))
                    .defaultHeaders(headers -> applyAuth(headers, target))
                    .build());
        }
    }

    /** Names of all configured targets, in configuration order. */
    public List<String> targetNames() {
        return List.copyOf(clients.keySet());
    }

    /**
     * Resolves a target name. A blank name is allowed when exactly one target is configured.
     */
    public String resolveTarget(String requested) {
        if (clients.isEmpty()) {
            throw new ActuatorException("No targets configured. Add at least one entry under actuator-mcp.targets "
                    + "(name + base-url) to the server's configuration.");
        }
        if (!StringUtils.hasText(requested)) {
            if (clients.size() == 1) {
                return clients.keySet().iterator().next();
            }
            throw new ActuatorException("Several targets are configured; pass one of: " + targetNames());
        }
        if (!clients.containsKey(requested)) {
            throw new ActuatorException("Unknown target '" + requested + "'. Configured targets: " + targetNames());
        }
        return requested;
    }

    /** GET an Actuator endpoint and parse the JSON body. */
    public JsonNode get(String target, String path) {
        return get(target, path, Collections.emptyMap());
    }

    /** GET an Actuator endpoint with query parameters (multi-valued as {@code key -> [v1, v2]}). */
    public JsonNode get(String target, String path, Map<String, List<String>> query) {
        String name = resolveTarget(target);
        String body = execute(name, path, () -> clients.get(name).get()
                .uri(uri -> applyQuery(uri.path(path), query).build())
                .accept(MediaType.APPLICATION_JSON, MediaType.valueOf("application/vnd.spring-boot.actuator.v3+json"))
                .retrieve()
                .body(String.class));
        try {
            return objectMapper.readTree(body == null ? "{}" : body);
        }
        catch (IOException ex) {
            throw new ActuatorException("Endpoint " + path + " on '" + name + "' did not return JSON", ex);
        }
    }

    /** GET the tail of the log file using an HTTP Range request. */
    public String getLogTail(String target, long bytes) {
        String name = resolveTarget(target);
        String body = execute(name, "/logfile", () -> clients.get(name).get()
                .uri("/logfile")
                .header(HttpHeaders.RANGE, "bytes=-" + bytes)
                .accept(MediaType.TEXT_PLAIN, MediaType.ALL)
                .retrieve()
                .body(String.class));
        return body == null ? "" : body;
    }

    /** POST a JSON body to an Actuator endpoint (used for write operations such as log levels). */
    public void post(String target, String path, Object payload) {
        String name = resolveTarget(target);
        execute(name, path, () -> {
            clients.get(name).post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
    }

    private <T> T execute(String name, String path, java.util.function.Supplier<T> call) {
        try {
            return call.get();
        }
        catch (RestClientResponseException ex) {
            throw new ActuatorException(explain(name, path, ex), ex);
        }
        catch (ResourceAccessException ex) {
            throw new ActuatorException("Could not reach target '" + name + "' (" + ex.getMostSpecificCause().getMessage()
                    + "). Is the application running and is base-url correct?", ex);
        }
    }

    static String explain(String name, String path, RestClientResponseException ex) {
        int status = ex.getStatusCode().value();
        if (status == HttpStatus.NOT_FOUND.value()) {
            String endpoint = path.replaceFirst("^/", "").split("/")[0];
            return "Endpoint '" + endpoint + "' is not available on '" + name + "'. Expose it in that app with "
                    + "management.endpoints.web.exposure.include=" + endpoint
                    + " (and, for logfile, set logging.file.name).";
        }
        if (status == HttpStatus.UNAUTHORIZED.value() || status == HttpStatus.FORBIDDEN.value()) {
            return "Access to " + path + " on '" + name + "' was refused (HTTP " + status
                    + "). Check username/password or bearer-token for this target.";
        }
        return "HTTP " + status + " from " + path + " on '" + name + "': " + ex.getStatusText();
    }

    private static UriBuilder applyQuery(UriBuilder uri, Map<String, List<String>> query) {
        query.forEach((key, values) -> values.forEach(value -> uri.queryParam(key, value)));
        return uri;
    }

    private static void applyAuth(HttpHeaders headers, Target target) {
        if (StringUtils.hasText(target.bearerToken())) {
            headers.setBearerAuth(target.bearerToken());
        }
        else if (StringUtils.hasText(target.username())) {
            headers.setBasicAuth(target.username(), target.password() == null ? "" : target.password());
        }
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
