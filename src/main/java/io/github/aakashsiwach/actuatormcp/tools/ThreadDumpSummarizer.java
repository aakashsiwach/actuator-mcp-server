package io.github.aakashsiwach.actuatormcp.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Map;
import java.util.TreeMap;

/**
 * Turns the (very long) {@code /actuator/threaddump} JSON into a short summary an
 * AI assistant can reason about: state counts, blocked threads and who holds the lock,
 * and busy RUNNABLE application threads.
 */
final class ThreadDumpSummarizer {

    private ThreadDumpSummarizer() {
    }

    static ObjectNode summarize(JsonNode dump, int frames, ObjectMapper mapper) {
        Map<String, Integer> states = new TreeMap<>();
        ObjectNode result = mapper.createObjectNode();
        ArrayNode blocked = mapper.createArrayNode();
        ArrayNode runnable = mapper.createArrayNode();

        for (JsonNode thread : dump.path("threads")) {
            String state = thread.path("threadState").asText("UNKNOWN");
            states.merge(state, 1, Integer::sum);

            if ("BLOCKED".equals(state)) {
                ObjectNode entry = describe(thread, frames, mapper);
                entry.put("waitingForLock", thread.path("lockName").asText(null));
                entry.put("lockOwner", thread.path("lockOwnerName").asText(null));
                blocked.add(entry);
            }
            else if ("RUNNABLE".equals(state) && !thread.path("daemon").asBoolean(false)
                    && isApplicationThread(thread)) {
                runnable.add(describe(thread, frames, mapper));
            }
        }

        int total = states.values().stream().mapToInt(Integer::intValue).sum();
        result.put("total", total);
        ObjectNode stateNode = result.putObject("byState");
        states.forEach(stateNode::put);
        result.set("blocked", blocked);
        result.set("busyApplicationThreads", runnable);
        if (blocked.size() > 0) {
            result.put("hint", "Threads are BLOCKED waiting for locks held by other threads. Check lockOwner "
                    + "for a cycle (deadlock) or a slow operation inside a synchronized block.");
        }
        return result;
    }

    private static ObjectNode describe(JsonNode thread, int frames, ObjectMapper mapper) {
        ObjectNode entry = mapper.createObjectNode();
        entry.put("name", thread.path("threadName").asText());
        ArrayNode stack = entry.putArray("stack");
        int count = 0;
        for (JsonNode frame : thread.path("stackTrace")) {
            if (count++ >= frames) {
                break;
            }
            stack.add(frame.path("className").asText() + "." + frame.path("methodName").asText()
                    + ":" + frame.path("lineNumber").asInt());
        }
        return entry;
    }

    /** Skips JVM-internal and idle I/O threads so the summary shows threads doing real work. */
    private static boolean isApplicationThread(JsonNode thread) {
        JsonNode top = thread.path("stackTrace").path(0);
        String frame = top.path("className").asText("") + "." + top.path("methodName").asText("");
        return !(frame.startsWith("sun.nio.ch.") || frame.contains("socketAccept")
                || frame.contains("epollWait") || frame.contains("KQueue") || frame.contains("Reference")
                || frame.startsWith("jdk.internal.misc.Unsafe.park"));
    }
}
