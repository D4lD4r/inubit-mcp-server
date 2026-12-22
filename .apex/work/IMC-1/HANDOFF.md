# Handoff — IMC-1 · Planning → Plan review (I15) · 2026-12-22 · after plan review round 8

## Status
All 11 findings of `plan-r8.md` (3 major, 8 minor) are worked in. The ten mandates stay in Draft; the spec pin is
unchanged (`4b4b97ac`). No open Question. PR #143 (documents only) is open and is merged with the approval.

## Next step
Plan review, file `plan-r9.md`, round 3 of 3 for this revision (r7 = round 1, r8 = round 2).

## Findings and where they are resolved
1. Configuration change: path form of the read (`~0`, `~1`), JSON type kept, list elements refused. research D-23,
   data-model.md "Type of a configuration value", T088 (`ConfigurationPatch`), T090, LS-4 steps 5a and 5b.
2. Rules for `rename.name` per `kind`, `DbToleranceChange` (new check L-34 in LS-4 step 3), `recipients`:
   data-model.md, contract, T080, T088, T089, T102a.
3. `newName`: name pattern, no `.`, `..` or leading `-` (D-24, T080).
4. Every `create -cu` in session form (D-7, D-25, T093a).
5. `createUser` refuses an existing login (D-25, T096, contract).
6. `createGroup`/`createRole` do not need L-32; they need a refusal by INUBIT or a list (D-16, D-32, T094, T096, LS-5).
7. Windows and non-ASCII message text: not yet verified there (D-33, T102a, LS-7).
8. T103 split into T103 (recording) and T103b to T103d (per story); the 9.0 comparison of D-30 is in T090.
9. T103a covers LS-9 steps 1 and 2; steps 3 to 5 run once in T107, after T105.
10. research.md introduction: L-1 … L-34.
11. Recipes, hotspot groups and touch sets completed from the file list of c98bd7e3 and from a search for the US4
    capability, port and tool names; mandate J also gets the groups `capability` and `tool`. All cards updated.

## Checked, and not checked
- Script: every open task belongs to exactly one mandate; class names of the tasks and of the recipes they name compared
  with the touch sets. What is left is only used there or covered by a `**` entry.
- Fixtures: 14 lists, mixed number/text types and keys with `/` confirmed in the recorded 8.1 and 9.0 configuration.
- Nothing was built or tested; no INUBIT system was contacted. The limits of L-34 are open until LS-4.

## Later
Owner actions for LS-1 to LS-9 are raised after the approval, because the command sets are part of the review.
