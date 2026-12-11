# Task review CI-WIN (Windows CI fix for PR #127) – round 1

**Verdict: APPROVED.** I found no blocker or major issues. The change fixes the four Windows failures in the tests, which is the right place: the production behaviour on Windows is correct, so no production code needs to change. Windows itself can only be confirmed by CI after the commit.

```
TASK: CI-WIN  ROUND: 1
STAGE1: PASS
STAGE2: PASS
TESTS: Maven not run by reviewer (orchestrator forbids it). Checked the orchestrator log /private/tmp/claude-502/s/671545454280/scratchpad/ci-win-test.log on macOS: ImportProtocolMissingTest 11/0/0/0, CliImportRunnerTest included in 25/0/0/0, BUILD SUCCESS. Windows can only be checked by CI.

FINDINGS:
- [minor] /Users/dadecker/Development/Privat/inubit-mcp-server-028a/src/test/java/de/dadecker/inubit/mcp/adapter/cli/CliImportRunnerTest.java:82 and /Users/dadecker/Development/Privat/inubit-mcp-server-028a/src/test/java/de/dadecker/inubit/mcp/application/ImportProtocolMissingTest.java:566 – the same `hostStdout` helper (and its Javadoc) is written twice – if the decoder's Windows rule changes, both copies must be updated – optionally move it into a shared test helper (e.g. next to `FakeProcessLauncher.fixtureText`), if that file is inside the mandate's touch set.

VERDICT: APPROVED
```

**Root cause**
- On Windows, `OutputDecoder.windows` (/Users/dadecker/Development/Privat/inubit-mcp-server-028a/src/main/java/de/dadecker/inubit/mcp/adapter/cli/OutputDecoder.java) turns CRLF into LF and keeps a CR that has no LF after it. That is the feature 013 FR-006 rule, so production is right.
- The tests compared the stored stdout against the raw fixture text. The `import_no_total` and `import_total_differs` fixtures still contain CRLF (6 and 7 CRs, attribute `-text`). On Windows the expected text therefore had CRs that the actual text did not.
- `import_no_protocol` has no CRs, so it passed. That matches the CI failure set exactly.
- The tests use the host decoder (`TestCliRunners.forHost`, line 100), so Windows CI really runs the Windows path.

**The fix**
- On Windows the expected stdout gets `replace("\r\n", "\n")`; on macOS and Linux it stays unchanged. That is exactly what the decoder does for these fixtures: they start with `JAV` (no byte order mark), and apart from the CRs they are plain printable ASCII, so the per-line code-page fallback never applies.
- Fixture bytes are unchanged (no diff under `src/test/resources`), so they stay as INUBIT-like as the README asks.
- The change touches only the two test files named in the task, and the reason and the log-line assertions are untouched.
- On POSIX, `outputLines` uses `String.lines()`, which already handles CRLF, so the check that no log line contains an output line works the same on both platforms.
