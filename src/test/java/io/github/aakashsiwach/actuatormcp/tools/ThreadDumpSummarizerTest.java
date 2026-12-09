package io.github.aakashsiwach.actuatormcp.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

class ThreadDumpSummarizerTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void countsStatesAndReportsBlockedThreadsWithLockOwner() throws Exception {
        JsonNode dump = mapper.readTree("""
                {"threads":[
                  {"threadName":"http-nio-8080-exec-1","threadState":"BLOCKED","daemon":true,
                   "lockName":"java.lang.Object@1a2b","lockOwnerName":"http-nio-8080-exec-2",
                   "stackTrace":[{"className":"com.acme.OrderService","methodName":"reserve","lineNumber":42}]},
                  {"threadName":"http-nio-8080-exec-2","threadState":"RUNNABLE","daemon":false,
                   "stackTrace":[{"className":"com.acme.InventoryClient","methodName":"call","lineNumber":88},
                                 {"className":"com.acme.OrderService","methodName":"reserve","lineNumber":40}]},
                  {"threadName":"Acceptor","threadState":"RUNNABLE","daemon":false,
                   "stackTrace":[{"className":"sun.nio.ch.Net","methodName":"accept","lineNumber":0}]},
                  {"threadName":"pool-1","threadState":"WAITING","daemon":false,"stackTrace":[]}
                ]}""");

        JsonNode summary = ThreadDumpSummarizer.summarize(dump, 1, mapper);

        assertThat(summary.path("total").asInt()).isEqualTo(4);
        assertThat(summary.path("byState").path("RUNNABLE").asInt()).isEqualTo(2);
        assertThat(summary.path("blocked").get(0).path("lockOwner").asText()).isEqualTo("http-nio-8080-exec-2");
        assertThat(summary.path("busyApplicationThreads")).hasSize(1);
        assertThat(summary.path("busyApplicationThreads").get(0).path("stack")).hasSize(1);
        assertThat(summary.has("hint")).isTrue();
    }
}
