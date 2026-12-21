# Notes for the coding agent

- Read `LEARNINGS.md` at the start of a session and add a line each time a change is corrected. Record unfinished tasks in `IMPOSSIBLE.md`.
- Spec and plan: `agent-skills/` is a local working folder, ignored by git and kept in the maintainer's private notes. Anything not in the spec is out of V1.
- TDD: red `test:` commit, then green `feat:` commit. `./mvnw verify` green without a model; `./mvnw verify -Ppit` at 80 % per module.
- Real-model tests carry `@Tag("model")`; `ANTHROPIC_*` variables come from the environment, never from a file.
- No comments or Javadoc in code. English everywhere except `docs/devcontainer.md`.
- Commits `type(scope): description`, no tool name, no co-author line.
