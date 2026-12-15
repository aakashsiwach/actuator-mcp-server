package io.github.aakashsiwach.actuatormcp.tools;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.aakashsiwach.actuatormcp.client.ActuatorClient;
import io.github.aakashsiwach.actuatormcp.client.ActuatorException;
import io.github.aakashsiwach.actuatormcp.config.ActuatorMcpProperties;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.util.StringUtils;

/**
 * The MCP tools. Each method returns compact JSON (or plain text for logs) so the
 * AI assistant gets the useful part of an Actuator response without the noise.
 */
public class ActuatorTools {

    private static final String TARGET_DESC =
            "Target application name from list_targets. May be omitted when only one target is configured.";

    private static final Set<String> LOG_LEVELS = Set.of("TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL", "OFF");

    /** Metrics the {@code diagnose} tool samples when they exist on the target. */
    static final List<String> KEY_METRICS = List.of(
            "process.cpu.usage",
            "system.cpu.usage",
            "jvm.memory.used",
            "jvm.memory.max",
            "jvm.threads.live",
            "jvm.gc.pause",
            "hikaricp.connections.active",
            "hikaricp.connections.pending",
            "http.server.requests");

    private final ActuatorClient client;
    private final ActuatorMcpProperties properties;
    private final ObjectMapper mapper;

    public ActuatorTools(ActuatorClient client, ActuatorMcpProperties properties, ObjectMapper mapper) {
        this.client = client;
        this.properties = properties;
        this.mapper = mapper;
    }

    @Tool(name = "list_targets", description = "List the Spring Boot applications this server can inspect. "
            + "Call this first if you do not know the target names.")
    public String listTargets() {
        ObjectNode result = mapper.createObjectNode();
        ArrayNode targets = result.putArray("targets");
        client.targetNames().forEach(targets::add);
        result.put("writesEnabled", properties.allowWrites());
        return write(result);
    }

    @Tool(name = "get_health", description = "Get the health status of an application and each of its "
            + "health components (database, disk space, Kafka, Redis, custom indicators).")
    public String getHealth(@ToolParam(description = TARGET_DESC, required = false) String target) {
        return write(client.get(target, "/health"));
    }

    @Tool(name = "get_info", description = "Get build, git and custom info published by the application "
            + "(version, commit, build time).")
    public String getInfo(@ToolParam(description = TARGET_DESC, required = false) String target) {
        return write(client.get(target, "/info"));
    }

    @Tool(name = "list_metrics", description = "List the names of metrics the application publishes, optionally "
            + "filtered by a substring such as 'jvm', 'http' or 'hikari'.")
    public String listMetrics(
            @ToolParam(description = TARGET_DESC, required = false) String target,
            @ToolParam(description = "Case-insensitive substring to filter metric names", required = false) String filter) {
        JsonNode names = client.get(target, "/metrics").path("names");
        ArrayNode result = mapper.createArrayNode();
        names.forEach(name -> {
            if (matches(name.asText(), filter)) {
                result.add(name.asText());
            }
        });
        return write(result);
    }

    @Tool(name = "get_metric", description = "Get the current value of one metric, e.g. 'jvm.memory.used' or "
            + "'http.server.requests'. Tags narrow the measurement, e.g. ['uri:/api/orders', 'status:500'].")
    public String getMetric(
            @ToolParam(description = TARGET_DESC, required = false) String target,
            @ToolParam(description = "Metric name, e.g. jvm.memory.used") String metricName,
            @ToolParam(description = "Optional tags in key:value form", required = false) List<String> tags) {
        requirePathSegment(metricName, "metricName", "[A-Za-z0-9_.-]+");
        Map<String, List<String>> query = (tags == null || tags.isEmpty()) ? Map.of() : Map.of("tag", tags);
        JsonNode metric = client.get(target, "/metrics/" + metricName, query);
        return write(metric);
    }

    @Tool(name = "get_env_property", description = "Get the resolved value of one configuration property and "
            + "which property source set it (application.yml, env var, ...). Actuator masks secrets.")
    public String getEnvProperty(
            @ToolParam(description = TARGET_DESC, required = false) String target,
            @ToolParam(description = "Property name, e.g. spring.datasource.url") String propertyName) {
        requirePathSegment(propertyName, "propertyName", "[A-Za-z0-9_.-]+");
        return write(client.get(target, "/env/" + propertyName));
    }

    @Tool(name = "search_beans", description = "Find Spring beans whose name or type contains a substring and "
            + "show their type, scope and dependencies. Useful for checking whether auto-configuration created a bean.")
    public String searchBeans(
            @ToolParam(description = TARGET_DESC, required = false) String target,
            @ToolParam(description = "Case-insensitive substring of the bean name or class") String filter) {
        requireText(filter, "filter");
        ArrayNode result = mapper.createArrayNode();
        for (JsonNode context : iterable(client.get(target, "/beans").path("contexts"))) {
            Iterator<Map.Entry<String, JsonNode>> beans = context.path("beans").fields();
            while (beans.hasNext()) {
                Map.Entry<String, JsonNode> bean = beans.next();
                String type = bean.getValue().path("type").asText();
                if (matches(bean.getKey(), filter) || matches(type, filter)) {
                    ObjectNode entry = result.addObject();
                    entry.put("name", bean.getKey());
                    entry.put("type", type);
                    entry.put("scope", bean.getValue().path("scope").asText());
                    entry.set("dependencies", bean.getValue().path("dependencies"));
                }
            }
        }
        return write(result);
    }

    @Tool(name = "get_mappings", description = "List HTTP endpoints (path patterns, HTTP methods and handler "
            + "method) of the application, optionally filtered by a path substring such as '/api/orders'.")
    public String getMappings(
            @ToolParam(description = TARGET_DESC, required = false) String target,
            @ToolParam(description = "Case-insensitive substring of the path or handler", required = false) String filter) {
        ArrayNode result = mapper.createArrayNode();
        for (JsonNode context : iterable(client.get(target, "/mappings").path("contexts"))) {
            for (JsonNode servlet : iterable(context.path("mappings").path("dispatcherServlets"))) {
                for (JsonNode mapping : servlet) {
                    JsonNode conditions = mapping.path("details").path("requestMappingConditions");
                    String handler = mapping.path("handler").asText();
                    String patterns = conditions.path("patterns").toString();
                    if (!matches(patterns, filter) && !matches(handler, filter)) {
                        continue;
                    }
                    ObjectNode entry = result.addObject();
                    if (conditions.isMissingNode()) {
                        entry.put("predicate", mapping.path("predicate").asText());
                    }
                    else {
                        entry.set("patterns", conditions.path("patterns"));
                        entry.set("methods", conditions.path("methods"));
                    }
                    entry.put("handler", handler);
                }
            }
        }
        return write(result);
    }

    @Tool(name = "get_loggers", description = "Show configured and effective log levels for loggers whose name "
            + "contains a substring, e.g. 'org.hibernate.SQL' or 'com.mycompany'.")
    public String getLoggers(
            @ToolParam(description = TARGET_DESC, required = false) String target,
            @ToolParam(description = "Case-insensitive substring of the logger name") String filter) {
        requireText(filter, "filter");
        ObjectNode result = mapper.createObjectNode();
        Iterator<Map.Entry<String, JsonNode>> loggers = client.get(target, "/loggers").path("loggers").fields();
        while (loggers.hasNext()) {
            Map.Entry<String, JsonNode> logger = loggers.next();
            if (matches(logger.getKey(), filter)) {
                result.set(logger.getKey(), logger.getValue());
            }
        }
        return write(result);
    }

    @Tool(name = "set_log_level", description = "Change a logger's level at runtime without restarting, e.g. turn "
            + "on DEBUG for 'org.springframework.web' while reproducing a bug. Disabled unless the server is "
            + "started with actuator-mcp.allow-writes=true. Pass level null to reset to the inherited level.")
    public String setLogLevel(
            @ToolParam(description = TARGET_DESC, required = false) String target,
            @ToolParam(description = "Logger name, e.g. org.springframework.web or ROOT") String loggerName,
            @ToolParam(description = "TRACE, DEBUG, INFO, WARN, ERROR, OFF, or null to reset", required = false)
            String level) {
        if (!properties.allowWrites()) {
            throw new ActuatorException("Changing log levels is disabled. Start the MCP server with "
                    + "actuator-mcp.allow-writes=true to allow it.");
        }
        requirePathSegment(loggerName, "loggerName", "[A-Za-z0-9_.$-]+");
        String normalized = StringUtils.hasText(level) && !"null".equalsIgnoreCase(level)
                ? level.trim().toUpperCase(Locale.ROOT) : null;
        if (normalized != null && !LOG_LEVELS.contains(normalized)) {
            throw new ActuatorException("Unknown level '" + level + "'. Use one of " + new TreeSet<>(LOG_LEVELS));
        }
        ObjectNode body = mapper.createObjectNode();
        if (normalized == null) {
            body.putNull("configuredLevel");
        }
        else {
            body.put("configuredLevel", normalized);
        }
        client.post(target, "/loggers/" + loggerName, body);
        return write(client.get(target, "/loggers/" + loggerName));
    }

    @Tool(name = "get_thread_summary", description = "Summarise the JVM's threads: counts per state, BLOCKED "
            + "threads with the lock owner, and the top stack frames of busy threads. Use it to investigate "
            + "hangs, deadlocks and exhausted thread pools.")
    public String getThreadSummary(
            @ToolParam(description = TARGET_DESC, required = false) String target,
            @ToolParam(description = "Stack frames to keep per thread (default 8)", required = false) Integer frames) {
        int depth = frames == null || frames < 1 ? 8 : Math.min(frames, 50);
        return write(ThreadDumpSummarizer.summarize(client.get(target, "/threaddump"), depth, mapper));
    }

    @Tool(name = "tail_log", description = "Return the last lines of the application's log file. Requires the "
            + "logfile endpoint (logging.file.name set and logfile exposed).")
    public String tailLog(
            @ToolParam(description = TARGET_DESC, required = false) String target,
            @ToolParam(description = "Number of lines (default 100, max 1000)", required = false) Integer lines) {
        int count = lines == null || lines < 1 ? 100 : Math.min(lines, 1000);
        long requestedBytes = count * 300L;
        String text = client.getLogTail(target, requestedBytes);
        String[] all = text.split("\\R");
        int start = Math.max(0, all.length - count);
        // When we received a full byte range, its first line is usually cut in the middle; drop it.
        if (start == 0 && all.length > 1 && text.length() >= requestedBytes) {
            start = 1;
        }
        return truncate(String.join("\n", Arrays.copyOfRange(all, start, all.length)));
    }

    @Tool(name = "diagnose", description = "One-call health check of an application: overall health, key "
            + "metrics (CPU, memory, threads, GC, DB pool, HTTP requests) and thread states. Start here when "
            + "someone says an app is slow or failing.")
    public String diagnose(@ToolParam(description = TARGET_DESC, required = false) String target) {
        String name = client.resolveTarget(target);
        ObjectNode report = mapper.createObjectNode();
        report.put("target", name);
        List<String> unavailable = new ArrayList<>();

        try {
            report.set("health", client.get(name, "/health"));
        }
        catch (ActuatorException ex) {
            unavailable.add("health: " + ex.getMessage());
        }

        ObjectNode metrics = report.putObject("metrics");
        try {
            Set<String> published = new HashSet<>();
            client.get(name, "/metrics").path("names").forEach(n -> published.add(n.asText()));
            for (String metric : KEY_METRICS) {
                if (published.contains(metric)) {
                    metrics.set(metric, measurements(client.get(name, "/metrics/" + metric)));
                }
            }
        }
        catch (ActuatorException ex) {
            unavailable.add("metrics: " + ex.getMessage());
        }

        try {
            JsonNode summary = ThreadDumpSummarizer.summarize(client.get(name, "/threaddump"), 3, mapper);
            report.set("threads", summary);
        }
        catch (ActuatorException ex) {
            unavailable.add("threaddump: " + ex.getMessage());
        }

        if (!unavailable.isEmpty()) {
            ArrayNode notes = report.putArray("unavailable");
            unavailable.forEach(notes::add);
        }
        return write(report);
    }

    private ObjectNode measurements(JsonNode metric) {
        ObjectNode values = mapper.createObjectNode();
        metric.path("measurements").forEach(m -> values.set(m.path("statistic").asText(), m.path("value")));
        if (metric.hasNonNull("baseUnit")) {
            values.put("unit", metric.path("baseUnit").asText());
        }
        return values;
    }

    private String write(JsonNode node) {
        try {
            return truncate(mapper.writeValueAsString(node));
        }
        catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String truncate(String text) {
        int max = properties.maxResponseChars();
        if (max <= 0 || text.length() <= max) {
            return text;
        }
        return text.substring(0, max) + "\n... [truncated " + (text.length() - max)
                + " characters; use a filter to narrow the result]";
    }

    private static boolean matches(String value, String filter) {
        return !StringUtils.hasText(filter)
                || value.toLowerCase(Locale.ROOT).contains(filter.trim().toLowerCase(Locale.ROOT));
    }

    private static void requireText(String value, String name) {
        if (!StringUtils.hasText(value)) {
            throw new ActuatorException("Parameter '" + name + "' is required.");
        }
    }

    private static void requirePathSegment(String value, String name, String allowedPattern) {
        requireText(value, name);
        if (!value.matches(allowedPattern)) {
            throw new ActuatorException(
                    "Parameter '" + name + "' contains unsupported path characters.");
        }
    }

    private static Iterable<JsonNode> iterable(JsonNode objectNode) {
        List<JsonNode> values = new ArrayList<>();
        objectNode.elements().forEachRemaining(values::add);
        return values;
    }
}
