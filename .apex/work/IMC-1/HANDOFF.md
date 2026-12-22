# Handoff — IMC-1 · Plan review · 2026-12-22 · findings of r11 worked in, ready for round 6 of 7

## Status
The four findings of plan review r11 (1 major, 3 minor) are worked in, commit 20f791d0. All ten mandate cards are updated
to this commit and stay in Draft. The spec pin is unchanged (`4b4b97ac`). PR #143 (documents only) is open and is merged
with the approval. No open Question.

## Findings of r11 and where they are resolved
| Finding | Resolution | Place |
|---|---|---|
| 1 (major) recipients of `sendMessage` on 9.0 | New live check L-36: does `--who` list a Workbench login by its INUBIT login? Asked per version. Yes: `sendMessage` is offered, on 9.0 also the view `logins`. No: not offered, row excluded (FR-002). LS-7 needs the operator's confirmation that nobody else is logged in | research D-34; live-checks.md LS-7 step 0 and fallback, LS-8; T102a, T103, T103d; contract `read_users`, `administer_users`; touch sets H and I; IMC-56, IMC-57 |
| 2 (minor) L-35 missing in the contract | named beside L-17, `deleteMessage` included, sentence for description and empty page | contracts/mcp-tools-delta.md |
| 3 (minor) `InubitRefusal` can get lost | `withNode` and `withWarnings` keep the type; runners use it; the test per text calls the port | research D-29; refusal rule and T068 in tasks.md; touch set A (`InubitRefusalTest`) |
| 4 (minor) files of T087a if F comes before E | they move to F with the task | plan.md "Why a chain" |

## Beyond the findings
- L-36 is also asked on 8.1: T028a left open whether `--who` shows the INUBIT login or the operating-system user, and no
  Workbench login was recorded there. The same rule holds for both versions.
- If L-36 shows a Workbench login on 9.0, the view `logins` is offered there. The owner refused it on 2026-11-14 because
  the listing showed no client connection; that reason would then be gone (D-34).
- Fixture READMEs are named in the delivery recipe and in the touch sets (base, I).

## Next
- Plan review `plan-r12.md`, round 6 of 7. `plan-r13.md` is round 7 of 7, the last round granted by IMC-61. It ends like
  the third: approval, or a new Question card and the flag.

## Checked, and not checked
- The coverage gate was read in the code: an action whose declared entry is not reachable is refused before any call.
- Every card was read back after the edit; its touch set is taken from plan.md. The `requires` chain is linked.
- Nothing was built or tested; no INUBIT system was contacted.

## Later
- Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
- IMC-12 (open) is the same defect as T087a; whichever is delivered first makes the other void.
