# Approved MCP contract tasks

Each task: a red `test:` commit, then a green `feat:` commit. Verify: `./mvnw verify` (after `memory_pressure -Q` ≥ 30 % and no `k6`).

- [ ] C1 Reader for any list method
  - Acceptance: `list(method, field)` sends `Mcp-Method: <method>`, follows `nextCursor`, refuses after 100 pages; `listIfServed` returns empty on `-32601`, fails on other errors; `read()` messages unchanged.
  - Verify: `./mvnw verify -pl mcp -am`
  - Files: `mcp/.../McpCatalogReader.java`, `McpCatalogReaderTest.java`
- [ ] C2 Canonical contract
  - Acceptance: four sections read from a server, unserved ones absent; items sorted by `name` / `uri` / `uriTemplate`; keys sorted; same bytes whatever the order; `parse(toJson())` round trip; `catalog()` fingerprint equals the V1 reader's.
  - Verify: `./mvnw verify -pl contract -am`
  - Files: `pom.xml`, `contract/pom.xml`, `McpContract.java`, `McpContractTest.java`
- [ ] C3 Element diff
  - Acceptance: added, removed, description (old/new lines), input and output schema, one line per annotation key, other fields, section added/removed, stable order, empty when equal.
  - Verify: `./mvnw verify -pl contract -am`
  - Files: `McpContractDiff.java`, `McpContractDiffTest.java`
- [ ] C4 Approved-file assertion
  - Acceptance: match passes and removes a leftover received file; difference writes received and fails with the full message; missing approved file fails; approve writes outside CI only; CI detection `mcpcontract.ci` > `CI` / `GITHUB_ACTIONS`; relative paths against `mcpcontract.dir`.
  - Verify: `./mvnw verify -pl contract -am`
  - Files: `ApprovalSettings.java`, `McpContractAssert.java`, `McpContractAssertions.java`, tests
- [ ] Checkpoint A: `./mvnw verify -Ppit -pl mcp,contract -am` ≥ 80 %
- [ ] C5 Spring AI MODERN integration
  - Acceptance: committed `mcp-contract.json` matches the club server; FAQ description fails naming only `refund_ticket` description, received file written.
  - Verify: `./mvnw verify -pl spring-ai -am`
  - Files: `spring-ai/pom.xml`, `ClubContractTest.java`, `ClubContractDriftTest.java`, `spring-ai/src/test/resources/mcp-contract.json`
- [ ] C6 README
  - Acceptance: section "Approved MCP contract" with example, real diff, contract / cassette link; module table updated.
  - Files: `README.md`
- [ ] C7 Markdown page
  - Acceptance: fingerprint, tools (title, description, annotations, parameter table, output schema), prompts with arguments, resources, templates; only served sections.
  - Verify: `./mvnw verify -pl contract -am`
  - Files: `McpContractMarkdown.java`, `McpContractMarkdownTest.java`
- [ ] Checkpoint: Complete — `./mvnw verify`, `./mvnw verify -Ppit -pl contract -am`, grep, commit log check.
