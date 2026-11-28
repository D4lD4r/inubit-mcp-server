# Open minor findings (for the cleanup pass before the PR)

- T002: three fixture READMEs (`admin-model-node-by-model-central-backend`, `-sd-ext-system-2`, `-managed-module`) have the probe paragraph inserted mid-sentence.
- T005: `ExternalSystems.java:65` takes a truncated `Module` entry as a linked name (and line 46 a truncated `ResourceType`); skip it with a warning like a masked one.
- T007: `ManagementMatcher.java:184` compares values cut by `ItemBounds` (`truncated()`); skip truncated properties on either side.
- T008: `ManagementService.java:225-254` – an element with a node id that is not 1–10 digits makes the whole load fail; skip such nodes with a sanitized WARN, add a test.
- T008: `ManagementService.java:171-174` – an interrupted caller gets the "budget reached" text; give it its own `TIMEOUT` reason as `PartnerService.awaitReference`.
- T009: `ManagementServiceTest.anOwnPropertiesReadBeyondTheRemainingBudgetIsATimeoutAndIsStopped` does not prove the remaining (not the full) budget is used; delay the index read and check the total wait.
- T009: `ManagementService.java:62` – a supplier returning `null` fails `forModule`; treat it as `INTERNAL` or document the non-null contract.
- T010: `InventoryServiceManagementTest.java:154-156` leak check covers only results (logs/excerpts left to T014).
- T011: `ManagementBounds.java:83` – the size floor (one element, warnings/reasons untouched) can exceed the 25 % share at the minimum budget; document it or pin the realistic case with a size assertion.
- T012: `GetInventoryItemToolTest.java:484` duplicates `DiagnosisToolFixture.assertMatchesOutputSchema`; share a `validateOutputSchema` helper.
- T012: `GetInventoryItemToolTest.java:576` – negative schema tests only for not_managed+elements; add a parameterized mutate-and-reject test for the other rules.
- T014: `ManagementSecretLeakTest.java:322-343` – the XML 500 variant only tests the password (tags stay, planted values past 500 chars); compute the excerpt position per variant or document it.
- T015: line wraps in `ModelDetailService.java:107` (Javadoc) and `ModelDetailServiceManagementTest.java:151`.
- T016: `ReadModelDetailsToolTest.java:383-429` rebuilds ~45 lines of production wiring; move it into `ManagementFixture` (also used by other tests).
- T016: `ModelDetailsV81ContractTest.java:87` – derive `MODULES` from `NODES` (cosmetic).
- T018: `ManagementService.forSystemDiagram` NOT_FOUND message differs from research D-8's wording (same meaning); align or update D-8.
- T018: `InventoryServiceManagementTest.diagram()` leak check covers results only, not logs.
- T018: `ManagementBounds.cutTexts(SystemDiagramManagement)` also cuts `nodeId` (dead work).
