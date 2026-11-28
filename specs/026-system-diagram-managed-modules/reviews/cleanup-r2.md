TASK: Cleanup pass 026, round 2 (minors from reviews/cleanup-r1.md)  ROUND: 2
STAGE1: PASS
STAGE2: PASS
TESTS: `PATH=/opt/homebrew/bin:$PATH mvn -o -q test -Dtest='ManagementServiceTest,ManagementServicePerformanceTest,ManagementFixturesTest,InventoryServiceManagementTest,PackageBoundaryTest' -DargLine=-Djava.io.tmpdir=/private/tmp/inubit-026-tmp`: exit 0. ManagementServiceTest 36 (incl. `anInterruptedOwnPropertiesWaitIsATimeoutThatNamesTheDeadlineNotTheBudget`), ManagementServicePerformanceTest 1, ManagementFixturesTest 15, InventoryServiceManagementTest 16, PackageBoundaryTest 24.

Scope: only the 4 expected files.
- (1) ManagementService.java:303-306: the `InterruptedException` branch returns `ownPropertiesStopped` (lines 532-537), TIMEOUT "The read of the own properties of '<name>' on <server> was stopped because the call reached its deadline", next step "Retry in a moment", worded like `stopped()` without "fills the cache" (the read is interrupted and not cached); both interrupt flags kept; Javadoc updated. The new test would have failed against the old text.
- (2) Both READMEs open the last paragraph with "It has the ResourceType HTTP Connector, …"; prefix and probe date unchanged.
- (3) `forSystemDiagram` Javadoc (lines 189-191) gained the sentence on invalid node ids → NOT_FOUND.

FINDINGS:
none

PREVIOUS FINDINGS: all three resolved.

VERDICT: APPROVED
