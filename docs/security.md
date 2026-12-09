# Security

Actuator exposes sensitive information about an application. Treat this server like any other tool that can read your production diagnostics.

## What this server does

- Sends **GET** requests to the Actuator endpoints you expose.
- Sends a **POST** to `/loggers/{name}` only when `actuator-mcp.allow-writes=true` and the assistant calls `set_log_level`.
- Never calls `shutdown`, `heapdump`, `restart`, `refresh` or any other endpoint that changes state.
- Runs locally as a child process of your AI client, over STDIO. It opens no network port.

## Recommendations for the apps you inspect

1. **Expose only what you need.** For read-only triage, `health,info,metrics,mappings,beans,threaddump` is usually enough.
2. **Use a separate management port** (`management.server.port`) that is not reachable from the internet.
3. **Protect Actuator with Spring Security** and give this server its own credentials (`username`/`password` or `bearer-token`).
4. **Keep secrets masked.** Leave `management.endpoint.env.show-values` at its default (`never`) or `when-authorized` so passwords and tokens are shown as `******`.
5. **Remember what the model sees.** Tool results are sent to your AI provider. Don't point the server at systems whose data you aren't allowed to share with that provider.

## Reporting a vulnerability

Please don't open a public issue. Use GitHub's **Report a vulnerability** button on the Security tab of this repository.
