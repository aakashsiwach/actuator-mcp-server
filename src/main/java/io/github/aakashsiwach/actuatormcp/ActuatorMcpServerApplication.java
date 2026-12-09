package io.github.aakashsiwach.actuatormcp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point. The app runs as an MCP server over STDIO, so an AI client
 * (Claude Desktop, Cursor, VS Code, ...) starts it as a child process and talks
 * to it through stdin/stdout.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ActuatorMcpServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ActuatorMcpServerApplication.class, args);
    }
}
