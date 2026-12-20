# Contributing

Thanks for your interest. The project is small on purpose: one question (does the model still pick this MCP tool?), answered well.

## Before you start

- Open an issue first for anything bigger than a bug fix, so we agree on the scope. The current boundary is in [`agent-skills/SPEC.md`](agent-skills/SPEC.md); its "Out of Scope" list is the backlog.
- Java 25 and the Maven wrapper (`./mvnw`) are all you need. The devcontainer gives you both.

## Workflow

1. Write the failing test first, then the code. One `test:` commit (red) and one `feat:` or `fix:` commit (green) per change is the house style.
2. `./mvnw verify` must stay green without any model key.
3. `./mvnw verify -Ppit` must keep every module at 80 % mutation score or more. Do not exclude classes and do not weaken tests to reach it.
4. Tests that call a real model carry `@Tag("model")` and are excluded from `verify`. Run them with `-Dexcluded=none -Dgroups=model`; keys come from the environment only, never from a file.
5. Approved files hold decisions only (choices, fingerprints, token counts). Never commit one that contains headers, keys or provider payloads.

## Style

- No comments and no Javadoc in the code: names and tests carry the meaning.
- Records and small final classes, readable failure messages that say what to do next.
- Commit messages: `type(scope): description` (`feat(core): …`, `test(spring): …`).

## Licence

By contributing you agree that your contribution is licensed under Apache-2.0.
