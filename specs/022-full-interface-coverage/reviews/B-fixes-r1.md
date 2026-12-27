# Review B-fixes — round 1

```
TASK: Cleanup [US6] (minor findings of T075 to T078a)  ROUND: 1
STAGE1: PASS
STAGE2: PASS
TESTS: mvn -o -q test -Dtest='UploadFilesTest,NodeSecretsEntryTest,NodeSecretsTest,ConfigValidatorTest,ConfigSummaryTest': exit 0. No failures or errors, one skipped. UploadFilesTest 27, NodeSecretsEntryTest 13, NodeSecretsTest 68, NodeSecretsCredentialStoreTest 36, ConfigValidatorTest 236 (1 skipped), ConfigSummaryTest 82. LiveTarget was compiled; no live test ran.

FINDINGS:
none

Every listed item was checked against the diff and the code and is resolved. All ten changed files are in the touch set; no behaviour beyond the listed items.

VERDICT: APPROVED
```
