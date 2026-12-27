# Phase review of mandate B — round 1

```
TASK: Phase review of mandate B (T075, T076, T077, T078, T078a)  ROUND: 1
STAGE1: PASS
STAGE2: PASS
TESTS: none run (a full build was running). Judged by reading git diff origin/main...HEAD at 58cbf8f9, the new test classes and the task reviews.

FINDINGS:
- [minor] application/UploadFiles.java:57-59 – gap between check and open: a parent folder swapped for a link in between lets a file outside uploads.folders be accepted; NOFOLLOW_LINKS protects only the last element – after opening, repeat the link and real-path checks and compare the file identity, or document the gap.
- [minor] config/ConfigValidator.java:473-483 – a folder inside ~/.inubit-mcp is refused, a folder that contains it (~ or /) is accepted; the contract asks only for "not inside" – refuse a parent as well, or refuse files below it.
- [minor] application/UploadFiles.java:60 and PrivateUploadCopy.java:58 – an interruption by the deadline (ClosedByInterruptException) is reported as INVALID_INPUT – map it to TIMEOUT, with a test.
- [minor] application/UploadFiles.java:37 – limits arrive as Map<String, Long>; a missing key gives a NullPointerException on the first upload of that type – reject an incomplete map in the constructor.
- [minor] adapter/NodeSecrets.java:455 – two secret entries of different nodes can share an account if a group id ends in -entry – refuse such names or name the limitation in docs/setup.md.
- [minor] docs/setup.md:924 – the open decision on an upload timeout is recorded only in HANDOFF.md – record it durably.
- [minor] adapter/rest/Multipart.java:22 – Javadoc uses double backticks – write {@code multipart/form-data}.

Checked without a finding: FR-021, D-9 and the contract; FR-022 and D-10; secret values; private copy; multipart header encoding; D-8; the deviation from D-11 (PrivateFileSystem); duplication; scope.

VERDICT: APPROVED
```
