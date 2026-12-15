# Testing and security verification

## Automated verification

Run from the repository root:

```bash
mvn -B clean verify
```

The existing `ActuatorToolsTest` suite uses `MockRestServiceServer` to verify endpoint paths, query tags, target selection, response shaping, write gating, logger-level changes, Basic authentication and response truncation. `ActuatorClientSecurityTest` adds bearer-token precedence and verifies that 401/403 messages do not disclose upstream response bodies or configured credentials.

These are deterministic HTTP-client contract tests. They are not live integration tests against a separately deployed Spring Boot application, and they do not establish a security certification.

## Manual integration checklist (non-production target only)

1. Start a disposable Spring Boot application with Actuator and a dedicated management port.
2. Expose only the endpoints needed for the test. Avoid exposing `env`, `beans`, `threaddump` and `logfile) outside a trusted management network.
3. Configure one target with a short-lived, least-privilege credential. Prefer TLS when traffic leaves loopback.
4. Verify `list_targets`, `get_health`, `list_metrics` and `diagnose`.
5. Verify an unauthorized credential produces a sanitized error and does not return upstream response content.
6. Keep `allow-writes=false`; verify `set_log_level` is refused. Only in a disposable test app, enable writes and verify the level can be set and reset.
7. Remove test credentials and stop the disposable target.

## Security review checklist

- [ ] Target URLs are operator-controlled configuration, never supplied by an MCP caller.
- [ ] Management endpoints are not internet-exposed.
- [ ] Secrets are supplied through a secure local secret mechanism, not committed configuration.
- [ ] The Actuator account has only the permissions required for selected endpoints.
- [ ] `allow-writes` remains false unless an operator explicitly needs logger changes.
- [ ] Logs, issue reports and demos contain no bearer tokens, Basic credentials, environment values or private thread/log content.
- [ ] Timeouts and response-size limits remain enabled.
- [ ] A real integration run is recorded with target version, test date, endpoint exposure and redacted result.

## Coverage gaps to close before broad production use

- Live integration test against a disposable Spring Boot Actuator target.
- Authentication tests for bearer token and Basic auth against a real HTTP server.
- URL/target configuration validation and SSRF-oriented review of operator-configured destinations.
- Response redaction tests for sensitive Actuator payloads, beyond relying on upstream Actuator sanitization.
- Compatibility matrix across supported Spring Boot/Actuator versions.
- CI execution evidence for the exact commit being released.

Do not describe the project as production-certified or fully security-audited until these gaps have been reviewed and evidenced.
