TASK: T081  ROUND: 1 (follow-up fix, withoutHistory only)
STAGE1: PASS
STAGE2: PASS
TESTS: mvn -o -q test -Dtest='AdministrationBackupsTest,RestoreBackupAdministrationTest,PackageBoundaryTest,ArchiveReaderTest' → exit 0
  - AdministrationBackupsTest 16, RestoreBackupAdministrationTest 8, PackageBoundaryTest 24, ArchiveReaderTest 34; 0 failures, 0 errors, 0 skipped
  - No mutation tried, no full build run.

FINDINGS:
none

PREVIOUS FINDINGS: (the minor finding this fix addresses, from specs/022-full-interface-coverage/reviews/T081-r2.md)
- [minor] withoutHistory decompresses without a limit, and an unreadable ZIP becomes an UncheckedIOException → resolved.
  - Bound: `copy` checks the limit before it writes each 8 KiB chunk, and `remaining` carries across entries. The 128 MiB limit therefore applies to the total. The test uses two entries that are each below the limit and together exceed it.
  - Error: an IOException and an oversized export both become `UNEXPECTED_RESPONSE`. On the backup path, `exported` adds "nothing was sent" and the node. The truncated-ZIP test checks both and checks that no backup is stored.
  - Second constant: acceptable, because the application layer may not reference the adapter. `theExportBoundIsTheOneOfTheArchiveReader` fails if the two values diverge.
  - Skipped history entry: not counting it is safe for memory, because its bytes are discarded and never buffered.
  - Scope: only the two named files changed. The restore in ImportService uses the same method and gets the same bound and error code.
- The other two minor findings of T081-r2 (research.md D-15 table, direct test in V81ArtifactAdapterTest) are outside this fix and were not judged.

VERDICT: APPROVED
