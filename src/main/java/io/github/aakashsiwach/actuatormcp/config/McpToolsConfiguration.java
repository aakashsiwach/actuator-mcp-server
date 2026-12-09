package io.github.aakashsiwach.actuatormcp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.aakashsiwach.actuatormcp.client.ActuatorClient;
import io.github.aakashsiwach.actuatormcp.tools.ActuatorTools;
import java.net.http.HttpClient;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
public class McpToolsConfiguration {

    @Bean
    ActuatorClient actuatorClient(ActuatorMcpProperties properties, ObjectMapper objectMapper) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.timeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.timeout());
        RestClient.Builder builder = RestClient.builder().requestFactory(requestFactory);
        return new ActuatorClient(properties, builder, objectMapper);
    }

    @Bean
    ActuatorTools actuatorTools(ActuatorClient client, ActuatorMcpProperties properties, ObjectMapper objectMapper) {
        return new ActuatorTools(client, properties, objectMapper);
    }

    /** Exposes every {@code @Tool} method on {@link ActuatorTools} as an MCP tool. */
    @Bean
    ToolCallbackProvider actuatorToolCallbacks(ActuatorTools tools) {
        return MethodToolCallbackProvider.builder().toolObjects(tools).build();
    }
}
