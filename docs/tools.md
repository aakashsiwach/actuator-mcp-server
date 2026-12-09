# Tools reference

Every tool takes an optional `target` (the app name from `list_targets`). When only one target is configured you can leave it out.

## list_targets

Lists configured apps and whether write tools are enabled.

```json
{"targets":["orders","payments"],"writesEnabled":false}
```

## diagnose

The first thing to call when someone says "the app is slow" or "it's failing". Combines:

- `health` – the full `/actuator/health` response
- `metrics` – the current value of each of these, when the app publishes them: `process.cpu.usage`, `system.cpu.usage`, `jvm.memory.used`, `jvm.memory.max`, `jvm.threads.live`, `jvm.gc.pause`, `hikaricp.connections.active`, `hikaricp.connections.pending`, `http.server.requests`
- `threads` – the same summary as `get_thread_summary` (3 frames per thread)
- `unavailable` – any part that failed, with the reason (e.g. endpoint not exposed)

```json
{
  "target": "orders",
  "health": {"status": "UP", "components": {"db": {"status": "UP"}}},
  "metrics": {
    "hikaricp.connections.active": {"VALUE": 10.0},
    "hikaricp.connections.pending": {"VALUE": 14.0}
  },
  "threads": {"total": 212, "byState": {"BLOCKED": 0, "RUNNABLE": 18, "TIMED_WAITING": 160, "WAITING": 34}}
}
```

Here the assistant can point out that all 10 pool connections are busy and 14 requests are queued.

## get_health / get_info

Return the Actuator responses unchanged (truncated if very large).

## list_metrics

| Parameter | Description |
| --- | --- |
| `filter` | Optional case-insensitive substring, e.g. `jvm`, `http`, `hikari` |

## get_metric

| Parameter | Description |
| --- | --- |
| `metricName` | e.g. `http.server.requests` |
| `tags` | Optional list of `key:value`, e.g. `["uri:/api/orders", "status:500"]` |

## get_env_property

Returns the resolved value of one property and the property source it came from. Actuator masks values that look like secrets (`password`, `token`, `key`…) according to `management.endpoint.env.show-values`.

## search_beans

| Parameter | Description |
| --- | --- |
| `filter` | Required substring of the bean name or class |

Returns `name`, `type`, `scope` and `dependencies` for each match.

## get_mappings

| Parameter | Description |
| --- | --- |
| `filter` | Optional substring of the path or handler, e.g. `/api/orders` |

Returns path patterns, HTTP methods and the handler method of each MVC route. For WebFlux apps the raw predicate is returned.

## get_loggers

| Parameter | Description |
| --- | --- |
| `filter` | Required substring of the logger name |

## set_log_level

Disabled unless the server runs with `actuator-mcp.allow-writes=true`.

| Parameter | Description |
| --- | --- |
| `loggerName` | e.g. `org.springframework.web` or `ROOT` |
| `level` | `TRACE`, `DEBUG`, `INFO`, `WARN`, `ERROR`, `OFF`, or empty/`null` to reset |

Returns the logger's new configured and effective level.

## get_thread_summary

| Parameter | Description |
| --- | --- |
| `frames` | Stack frames per thread, default 8, max 50 |

Returns:

- `total` and `byState` counts
- `blocked` – BLOCKED threads with `waitingForLock` and `lockOwner`, so the assistant can spot deadlocks
- `busyApplicationThreads` – non-daemon RUNNABLE threads that are doing real work (idle socket/selector threads are skipped)

## tail_log

| Parameter | Description |
| --- | --- |
| `lines` | Default 100, max 1000 |

Uses an HTTP `Range` request so only the end of the file is downloaded. Needs `logging.file.name` (or `logging.file.path`) in the target app and the `logfile` endpoint exposed.
