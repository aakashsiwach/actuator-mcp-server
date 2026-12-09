# Architecture

```
src/main/java/io/github/aakashsiwach/actuatormcp
├── ActuatorMcpServerApplication.java   Spring Boot entry point
├── config
│   ├── ActuatorMcpProperties.java      actuator-mcp.* properties (targets, allow-writes, limits)
│   └── McpToolsConfiguration.java      wires the HTTP client and registers the tools with Spring AI
├── client
│   ├── ActuatorClient.java             one RestClient per target, auth headers, friendly errors
│   └── ActuatorException.java          errors with messages written for the assistant
└── tools
    ├── ActuatorTools.java              the @Tool methods exposed over MCP
    └── ThreadDumpSummarizer.java       turns /threaddump into a short summary
```

## Request flow

1. The AI client starts `java -jar actuator-mcp-server.jar ...` and speaks MCP (JSON-RPC) over stdin/stdout.
2. Spring AI's MCP server starter lists every `@Tool` method of `ActuatorTools` (registered through a `MethodToolCallbackProvider`) and generates JSON schemas from the parameters.
3. When the assistant calls a tool, `ActuatorTools` asks `ActuatorClient` for one or more endpoints of the chosen target.
4. The result is filtered or summarised, serialised to JSON and cut to `max-response-chars`.
5. Errors become `ActuatorException`s whose message tells the user what to change (expose an endpoint, fix credentials, start the app).

## Design choices

- **STDIO first.** Every popular MCP client supports it, and it needs no open port. Streamable HTTP is on the roadmap for shared/team deployments.
- **Summarise, don't dump.** Raw `/beans` or `/threaddump` responses can be megabytes. The tools return only fields the assistant needs, and always accept a filter.
- **Read-only by default.** The only write operation is behind an explicit flag.
- **No Actuator client library.** Plain `RestClient` + Jackson keeps the server small and works with any Spring Boot 2.x/3.x/4.x Actuator.

## Adding a tool

1. Add a method to `ActuatorTools` annotated with `@Tool(name = "...", description = "...")`. Write the description for the AI: say when to use the tool.
2. Annotate each parameter with `@ToolParam(description = ..., required = ...)`.
3. Return compact JSON via `write(...)` so results are truncated consistently.
4. Add a test to `ActuatorToolsTest` using `MockRestServiceServer`.
5. Document it in `docs/tools.md` and the README table.
