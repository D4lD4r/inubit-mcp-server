# Review B-phase-fixes — round 1

```
TASK: Phase fixes [US6] (minor findings of mandate-B-phase-r1)  ROUND: 1
STAGE1: PASS
STAGE2: PASS
TESTS: mvn -o -q test -Dtest='UploadFilesTest,PackageBoundaryTest,InubitHttpClientWriteTest,NodeSecretsEntryTest,ConfigValidatorTest': exit 0. UploadFilesTest 39, PackageBoundaryTest 24, InubitHttpClientWriteTest 17, NodeSecretsEntryTest 13, ConfigValidatorTest 236 (1 skipped); no failures or errors. Not checked: that the new tests failed before the fix (judged by reading), and Windows behaviour.

FINDINGS:
- [minor] docs/setup.md:1976-1978 – the condition "is or ends in entry" is incomplete: group acme-entry-x with entry Y and group acme with entry X_ENTRY_Y share an account – write "contains the word entry".

Checked without a finding: path recheck after the open; interruption gives TIMEOUT; limits checked in the constructor; folder that contains ~/.inubit-mcp and upload timeout recorded in docs/backlog.md; Multipart Javadoc; scope.

VERDICT: APPROVED

(After the review: the wording of the finding was applied as proposed.)
```
