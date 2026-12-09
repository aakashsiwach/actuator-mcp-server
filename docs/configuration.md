# Configuration

The server is a normal Spring Boot app, so every property can be set as a command-line argument, an environment variable or a YAML file.

## Properties

| Property | Default | Description |
| --- | --- | --- |
| `actuator-mcp.targets[n].name` | – | Short, unique name the assistant uses (`orders`) |
| `actuator-mcp.targets[n].base-url` | – | Actuator base URL **including** the base path (`http://localhost:8080/actuator`, or `http://host:9001/manage` if you changed `management.endpoints.web.base-path`) |
| `actuator-mcp.targets[n].username` | – | HTTP Basic user |
| `actuator-mcp.targets[n].password` | – | HTTP Basic password |
| `actuator-mcp.targets[n].bearer-token` | – | Bearer token; used instead of Basic when set |
| `actuator-mcp.allow-writes` | `false` | Enables `set_log_level` |
| `actuator-mcp.timeout` | `10s` | Connect and read timeout |
| `actuator-mcp.max-response-chars` | `20000` | Tool results longer than this are cut, with a note telling the assistant to filter |

## Command-line arguments (simplest for MCP clients)

```bash
java -jar actuator-mcp-server.jar \
  --actuator-mcp.targets[0].name=orders \
  --actuator-mcp.targets[0].base-url=http://localhost:8080/actuator \
  --actuator-mcp.targets[1].name=payments \
  --actuator-mcp.targets[1].base-url=http://localhost:8081/actuator \
  --actuator-mcp.targets[1].username=actuator \
  --actuator-mcp.targets[1].password=change-me
```

## A YAML file

Keeps secrets out of the MCP client config:

```yaml
# ~/.config/actuator-mcp/targets.yml
actuator-mcp:
  allow-writes: true
  targets:
    - name: orders
      base-url: http://localhost:8080/actuator
    - name: payments-staging
      base-url: https://payments.staging.internal/actuator
      bearer-token: ${PAYMENTS_ACTUATOR_TOKEN}
```

```bash
java -jar actuator-mcp-server.jar --spring.config.additional-location=file:${HOME}/.config/actuator-mcp/targets.yml
```

## Environment variables

Spring Boot's relaxed binding maps `ACTUATORMCP_TARGETS_0_NAME` to `actuator-mcp.targets[0].name` (dots become underscores, dashes are removed):

```json
{
  "mcpServers": {
    "spring-actuator": {
      "command": "java",
      "args": ["-jar", "/path/to/actuator-mcp-server.jar"],
      "env": {
        "ACTUATORMCP_TARGETS_0_NAME": "orders",
        "ACTUATORMCP_TARGETS_0_BASEURL": "http://localhost:8080/actuator"
      }
    }
  }
}
```

## Logs of the MCP server itself

STDIO servers must not print anything except protocol messages, so console logging is off. The server logs to `${java.io.tmpdir}/actuator-mcp-server.log`. Change it with `--logging.file.name=/some/path.log`.
