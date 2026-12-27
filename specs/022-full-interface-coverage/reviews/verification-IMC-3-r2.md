# Verification of mandate A (IMC-3), round 2

**Verdict**: APPROVED (0 blocker, 0 major, 4 open minor) | **Date**: 2026-12-27 | **By**: APEX verification run, independent of the execution run

**Verified**: PR #150 at d04e637a (last code commit 9fc0315c), against `spec.md` (pin 2a9c3f2b). This round checks the fixes
(diff c8e115c4..d04e637a) and runs the whole build again. The scenarios US5 AS1, AS2, AS5 to AS13 were read against the spec in
round 1 (`verification-IMC-3-r1.md`); apart from the fixes, that code is unchanged.

## Findings of round 1

| Finding | Result |
|---|---|
| 1, major: Windows build red | Fixed (2fa0ea48). The leak test reads the command from `startCliArguments()`. CI run 52068012936 at d04e637a: `windows` green, 12391 tests, no failure; the six tests of `RuntimeTransferSecretLeakTest` ran there |
| 2, major: refused admission audited without inputs (FR-023, SC-008) | Fixed (8fdfa2b1). `RuntimeTransferService` passes its own audit call to `ChangeGuard.admit`; a refused `export`, `resume` or `deleteBlocked` is recorded once, with inputs, reason, client and account. The first form of `admit` still serves `operate_server` and `manage_tags`; their records are the same |
| 3, minor: excerpt cut with a long filter | Fixed (17bacca8). The message names only the command |
| 4, minor: "two reads" in `contracts/configuration-delta.md:29` | Open, outside the touch set |
| 5, minor: `unreadAnswer` missing in `data-model.md` | Open, outside the touch set |

## New minor findings, known from the execution run

6. [minor] The audited input `reason` is cut but not masked by pattern. The audit log removes only secrets that are already registered, so a
   password typed there before any credentials were read is stored in clear text. This holds for the other change tools too. Since 8fdfa2b1 it
   also covers refusals at the admission. SC-005 is about secrets in INUBIT answers, so it is not violated. Candidate for a separate card.
7. [minor] `operate_server` and `manage_tags` audit a refused admission without inputs. This is US4, outside this mandate.

## Own runs (separate worktree at d04e637a, macOS)

| Check | Result |
|---|---|
| `mvn -o -B clean verify` | BUILD SUCCESS, 10:08 min; 12229 (62 skipped) + 18 + 4 tests, no failure |
| `python3 -I -m unittest discover -s tools/tests` | 441, OK |

CI of d04e637a, no condition (decisions/0028), ran all the same: `build` (Linux), `windows` and CodeQL green.

## Own mutations of the fixes

One at a time, with 153 targeted tests (green without a mutation); the source restored after each.

| Mutant | Red |
|---|---|
| the service uses the old `admit` (no inputs) | yes, 5 |
| account not set after an admission | yes, 1 |
| account not set on a refusal | yes, 6 |
| a refusal always in the step `PREVIEW` | yes, 3 |
| whole command line in the message of an unknown answer | yes, 2 |
| MCP client not passed to the audit | yes, 4 |

## Touch set and risk

- 169 changed files: 155 match `Touch set r6 (actual)` exactly, the other 14 are work state (`tasks.md`, `HANDOFF.md`, review files).
- Widened against the card by `ChangeGuard.java` and `ChangeGuardTest.java` (r5). The conditions of decisions/0031 hold: finding 2 could not be
  fixed without them, no other mandate was in Executing, they are no contract and no protected path, no new dependency, and the behaviour is
  what the spec asks. r5 was posted at 06:59.
- No workflow file, `pom.xml` or threshold changed. Risk class stays high.

## Not verified

- Against a server: `in (…)`, several conditions with `AND`, an export without `--excludeModel`. Smoke step 6 of `quickstart.md` was not run.
- A trial merge with the branch of PR #149 (IMC-66) has no text conflict; the merged state was not built.
