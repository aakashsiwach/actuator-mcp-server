# actuator-mcp-server

**Let Claude, Cursor or Copilot look inside your running Spring Boot apps.**

`actuator-mcp-server` is a [Model Context Protocol](https://modelcontextprotocol.io) (MCP) server that connects AI assistants to [Spring Boot Actuator](https://docs.spring.io/spring-boot/reference/actuator/index.html). Point it at one or more apps and ask questions in plain English:

> *"Why is the orders service slow right now?"*
> *"Is the Hikari pool exhausted on payments?"*
> *"Which bean is creating the second DataSource?"*
> *"Turn on DEBUG for org.springframework.web on orders while I reproduce the bug."*

The assistant calls the right Actuator endpoints, trims the huge JSON down to what matters, and answers with real numbers from your app instead of guesses.

[![CI](https://github.com/aakashsiwach/actuator-mcp-server/actions/workflows/ci.yml/badge.svg)](https://github.com/aakashsiwach/actuator-mcp-server/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-blue)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen)
![License](https://img.shields.io/badge/license-Apache%202.0-blue)

---

## Why

Actuator already knows almost everything about a running app: health, metrics, beans, config, HTTP routes, threads, logs. But reading it means curling endpoints and scrolling through thousands of lines of JSON. This server lets your AI assistant do that for you, safely and read-only by default.

- **One-call triage** – `diagnose` returns health, CPU, memory, GC, DB pool, HTTP stats and thread states together.
- **Small, focused answers** – thread dumps, beans and mappings are summarised and filtered before they reach the model.
- **Several apps at once** – configure `orders`, `payments`, `gateway`… and ask about any of them.
- **Safe by default** – read-only; the one write tool (`set_log_level`) is off unless you enable it. Secrets stay masked by Actuator.
- **Helpful errors** – if an endpoint isn't exposed, the assistant tells you the exact property to add.

## Tools

| Tool | What it does |
| --- | --- |
| `list_targets` | Lists the configured apps |
| `diagnose` | Health + key metrics + thread summary in one call |
| `get_health` | Overall and per-component health |
| `get_info` | Build, git and custom info |
| `list_metrics` / `get_metric` | Find and read Micrometer metrics, with tag filters |
| `get_env_property` | Resolved value of a property and where it came from |
| `search_beans` | Find beans by name or type, with scope and dependencies |
| `get_mappings` | HTTP routes, methods and handler methods |
| `get_loggers` / `set_log_level` | Read or change log levels at runtime |
| `get_thread_summary` | Thread states, BLOCKED threads and lock owners, busy threads |
| `tail_log` | Last N lines of the log file |

Details and example output: [docs/tools.md](docs/tools.md).

## Quick start

### 1. Expose Actuator in the app you want to inspect

```yaml
# application.yml of YOUR app (not this server)
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,env,beans,mappings,loggers,threaddump,logfile
  endpoint:
    health:
      show-details: always
logging:
  file:
    name: logs/app.log   # only needed for tail_log
```

> Only expose these endpoints on a management port or network you trust. See [docs/security.md](docs/security.md).

### 2. Build the server

```bash
git clone https://github.com/aakashsiwach/actuator-mcp-server.git
cd actuator-mcp-server
mvn -q package -DskipTests
# -> target/actuator-mcp-server.jar
```

Requires Java 21+ and Maven 3.9+.

### 3. Add it to your AI client

**Claude Desktop** (`claude_desktop_config.json`), **Cursor** (`.cursor/mcp.json`) and most MCP clients use the same shape:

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

**Claude Code**:

```bash
claude mcp add spring-actuator -- java -jar /absolute/path/to/actuator-mcp-server.jar \
  --actuator-mcp.targets[0].name=orders \
  --actuator-mcp.targets[0].base-url=http://localhost:8080/actuator
```

More clients (VS Code, Windsurf) and multi-target setups: [docs/clients.md](docs/clients.md).

### 4. Ask

> *"Run diagnose on orders and tell me if anything looks wrong."*

## Configuration

| Property | Default | Description |
| --- | --- | --- |
| `actuator-mcp.targets[n].name` | – | Short name the assistant uses |
| `actuator-mcp.targets[n].base-url` | – | Actuator base URL, e.g. `http://localhost:8080/actuator` |
| `actuator-mcp.targets[n].username` / `password` | – | Optional HTTP Basic credentials |
| `actuator-mcp.targets[n].bearer-token` | – | Optional bearer token (wins over Basic) |
| `actuator-mcp.allow-writes` | `false` | Enables `set_log_level` |
| `actuator-mcp.timeout` | `10s` | Connect/read timeout per call |
| `actuator-mcp.max-response-chars` | `20000` | Longer tool results are cut to protect the model's context |

Full reference, including YAML files and environment variables: [docs/configuration.md](docs/configuration.md).

## How it works

```
 AI client (Claude / Cursor / Copilot)
        │  MCP over STDIO
        ▼
 actuator-mcp-server  (Spring Boot + Spring AI MCP server)
        │  HTTP GET (POST only for set_log_level)
        ▼
 /actuator/* of your Spring Boot apps
```

Built with [Spring AI's MCP server starter](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html). Each tool is a plain `@Tool` method in [`ActuatorTools`](src/main/java/io/github/aakashsiwach/actuatormcp/tools/ActuatorTools.java). Architecture notes: [docs/architecture.md](docs/architecture.md).

## Roadmap

Streamable HTTP transport, Docker image, a sample app, `heapdump` analysis, Prometheus support and more: see [ROADMAP.md](ROADMAP.md). Ideas and pull requests are very welcome. Issues labelled [`good first issue`](https://github.com/aakashsiwach/actuator-mcp-server/labels/good%20first%20issue) are a good place to start.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). If this saves you a debugging session, a ⭐ helps other Spring developers find it.

## License

[Apache License 2.0](LICENSE)

## Architecture and security boundaries

```mermaid
flowchart LR
  CLIENT[AI client: Claude / Cursor / Copilot] <-->|MCP over STDIO| SERVER[Actuator MCP server]
  SERVER --> TOOLS[Typed MCP tools]
  TOOLS --> POLICY[Target allow-list and write gate]
  POLICY --> CLIENTHTTP[Actuator HTTP client]
  CLIENTHTTP -->|GET by default| APP1[Spring Boot app: orders]
  CLIENTHTTP -->|GET by default| APP2[Spring Boot app: payments]
  POLICY -. explicit opt-in POST .-> LOG[Actuator logger endpoint]
```

The server is a diagnostic bridge, not a general-purpose HTTP proxy. Configure only trusted Actuator base URLs on a management network. Keep Actuator endpoints behind application authentication and network controls; do not expose `env`, `beans`, `threaddump` or `logfile` publicly.

| Control | Default / expected behavior |
|---|---|
| Target selection | Only explicitly configured target names are addressable |
| HTTP methods | Read-only GET tools by default |
| Runtime writes | `set_log_level` requires `actuator-mcp.allow-writes=true` |
| Authentication | Optional per-target Basic or bearer credentials; bearer takes precedence |
| Response size | Bounded by `actuator-mcp.max-response-chars` |
| Upstream errors | Sanitized status/action guidance; upstream response bodies are not returned |

### Test and verify

Run the full Maven verification suite (including unit tests):

```bash
mvn -B clean verify
```

The tests use `MockRestServiceServer` for deterministic Actuator HTTP contracts. They do not prove compatibility with every Spring Boot Actuator version or a live secured target. Before connecting a real application, verify endpoint exposure, authentication, TLS/network policy and least-privilege management access in a non-production environment. Never paste real tokens or upstream environment values into issue reports.

For the test coverage map and manual integration checklist, see [docs/TESTING-AND-SECURITY.md](docs/TESTING-AND-SECURITY.md).
