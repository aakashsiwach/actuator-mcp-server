package io.github.aakashsiwach.actuatormcp.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration for the Spring Boot apps this server can inspect.
 *
 * <pre>
 * actuator-mcp:
 *   targets:
 *     - name: orders
 *       base-url: http://localhost:8080/actuator
 *       username: admin        # optional, HTTP Basic
 *       password: secret       # optional, HTTP Basic
 *       bearer-token: ey...    # optional, used instead of Basic
 *   allow-writes: false        # true enables set_log_level
 * </pre>
 *
 * @param targets          the applications that can be inspected
 * @param allowWrites      whether tools that change a target (log levels) are enabled
 * @param timeout          HTTP connect and read timeout per call
 * @param maxResponseChars responses longer than this are cut so they fit an AI context window
 */
@ConfigurationProperties(prefix = "actuator-mcp")
public record ActuatorMcpProperties(
        List<Target> targets,
        @DefaultValue("false") boolean allowWrites,
        @DefaultValue("10s") Duration timeout,
        @DefaultValue("20000") int maxResponseChars) {

    public ActuatorMcpProperties {
        targets = targets == null ? List.of() : List.copyOf(targets);
    }

    /**
     * One Spring Boot application.
     *
     * @param name        short name the AI uses to refer to this app, e.g. "orders"
     * @param baseUrl     Actuator base URL including the base path, e.g. http://localhost:8080/actuator
     * @param username    optional HTTP Basic user
     * @param password    optional HTTP Basic password
     * @param bearerToken optional bearer token; takes precedence over Basic
     */
    public record Target(String name, String baseUrl, String username, String password, String bearerToken) {
    }
}
