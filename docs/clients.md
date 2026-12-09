# Connecting AI clients

All examples assume you built the jar to `/absolute/path/to/actuator-mcp-server.jar`. Use an absolute path; MCP clients don't start the server from your project folder.

## Claude Desktop

Settings → Developer → Edit Config, then add:

```json
{
  "mcpServers": {
    "spring-actuator": {
      "command": "java",
      "args": [
        "-jar", "/absolute/path/to/actuator-mcp-server.jar",
        "--actuator-mcp.targets[0].name=orders",
        "--actuator-mcp.targets[0].base-url=http://localhost:8080/actuator"
      ]
    }
  }
}
```

Restart Claude Desktop. The tools appear under the tools (🔨) menu.

## Claude Code

```bash
claude mcp add spring-actuator -- java -jar /absolute/path/to/actuator-mcp-server.jar \
  --actuator-mcp.targets[0].name=orders \
  --actuator-mcp.targets[0].base-url=http://localhost:8080/actuator
```

Add `--scope project` to share it with your team through `.mcp.json`.

## Cursor

Create `.cursor/mcp.json` in your project (or `~/.cursor/mcp.json` for all projects) with the same `mcpServers` block as Claude Desktop.

## VS Code (GitHub Copilot agent mode)

Create `.vscode/mcp.json`:

```json
{
  "servers": {
    "spring-actuator": {
      "type": "stdio",
      "command": "java",
      "args": [
        "-jar", "/absolute/path/to/actuator-mcp-server.jar",
        "--actuator-mcp.targets[0].name=orders",
        "--actuator-mcp.targets[0].base-url=http://localhost:8080/actuator"
      ]
    }
  }
}
```

## Windsurf

Add the same `mcpServers` block to `~/.codeium/windsurf/mcp_config.json`.

## Testing without an AI client

Use the [MCP Inspector](https://github.com/modelcontextprotocol/inspector):

```bash
npx @modelcontextprotocol/inspector java -jar target/actuator-mcp-server.jar \
  --actuator-mcp.targets[0].name=orders \
  --actuator-mcp.targets[0].base-url=http://localhost:8080/actuator
```

## Troubleshooting

| Symptom | Fix |
| --- | --- |
| Client says the server failed to start | Run the same `java -jar ...` command in a terminal and check `${java.io.tmpdir}/actuator-mcp-server.log` |
| `Endpoint 'x' is not available` | Add it to `management.endpoints.web.exposure.include` in the target app |
| `Access ... was refused (HTTP 401)` | Set `username`/`password` or `bearer-token` for that target |
| `Could not reach target` | Check the app is running and `base-url` includes `/actuator` |
