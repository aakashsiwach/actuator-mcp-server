# Roadmap

Plans change with feedback. Comment on an issue or open a discussion if something here matters to you.

## v0.1 – first release (now)

- [x] STDIO MCP server on Spring AI
- [x] Multiple targets with Basic / bearer auth
- [x] Tools: diagnose, health, info, metrics, env, beans, mappings, loggers, set_log_level, thread summary, log tail
- [x] Output trimming and friendly errors
- [x] CI on every push and pull request
- [ ] Publish a release jar on GitHub Releases
- [ ] Demo GIF in the README (Claude Desktop diagnosing a slow sample app)

## v0.2 – easier to try

- [ ] `examples/demo-app`: a small Spring Boot app with a deliberately slow endpoint and a tiny Hikari pool, for demos and tests
- [ ] Docker image (`ghcr.io/aakashsiwach/actuator-mcp-server`)
- [ ] One-line install with JBang
- [ ] Integration test that starts the demo app and calls every tool

## v0.3 – more insight

- [ ] `get_conditions`: why an auto-configuration did or did not apply
- [ ] `get_scheduled_tasks`, `get_caches`, `get_flyway` / `get_liquibase`
- [ ] `get_http_exchanges`: recent requests with status and time
- [ ] Percentiles from `http.server.requests` when histograms are enabled
- [ ] MCP **resources** for health and info, so clients can attach them as context
- [ ] MCP **prompts**: "Investigate slow endpoint", "Explain startup failure"

## v0.4 – team use

- [ ] Streamable HTTP transport so one server can be shared
- [ ] Target discovery from Spring Boot Admin or Eureka
- [ ] Per-target allow-list of tools
- [ ] Prometheus as an alternative metrics source

## Good first issues

Small, self-contained tasks are labelled [`good first issue`](https://github.com/aakashsiwach/actuator-mcp-server/labels/good%20first%20issue). Pair up on any of them: add a `Co-authored-by:` line for everyone who worked on the change.
