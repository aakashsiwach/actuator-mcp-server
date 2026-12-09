# Contributing

Thanks for helping! Bug reports, docs fixes, new tools and ideas are all welcome.

## Getting started

```bash
git clone https://github.com/aakashsiwach/actuator-mcp-server.git
cd actuator-mcp-server
mvn verify          # compiles and runs the tests
```

You need Java 21+ and Maven 3.9+.

To try your change in a real client, build the jar (`mvn package -DskipTests`) and point Claude Desktop, Cursor or the MCP Inspector at it. See [docs/clients.md](docs/clients.md).

## Making a change

1. Open or pick an issue so we can agree on the approach. Issues labelled `good first issue` are small and well described.
2. Create a branch from `main`.
3. Keep the change focused, and add or update tests (`MockRestServiceServer` makes this easy; see `ActuatorToolsTest`).
4. Update `docs/` and the README tool table if behaviour changes.
5. Open a pull request using the template.

### Adding a tool

See "Adding a tool" in [docs/architecture.md](docs/architecture.md). Write the `@Tool` description for the AI model: say *when* to use the tool, not just what it returns.

## Pairing and co-authors

Working on something with someone else? Credit everyone who contributed by adding a trailer at the end of the commit message (one line per person, after a blank line):

```
Add get_conditions tool

Co-authored-by: Jane Doe <jane@example.com>
```

Use the email address linked to that person's GitHub account (or their `ID+username@users.noreply.github.com` address) so GitHub shows them as a co-author.

## Code style

- Java 21, standard Spring conventions, 4-space indentation.
- Tool results should be compact JSON and go through `write(...)` so they're truncated consistently.
- Error messages should tell the user what to do next.

## Code of conduct

Be kind and assume good intent. Harassment or personal attacks aren't tolerated.
