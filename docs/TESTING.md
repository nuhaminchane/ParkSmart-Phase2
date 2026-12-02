# Testing

## What was actually run when this project was prepared
* `javac` (JDK 21) compiled all main and test sources; the 50 Java tests below **passed**, executed with a minimal stand-in for JUnit 5 (real JUnit/Maven were not available offline). The tests use only standard JUnit 5 APIs (`@Test`, `@BeforeEach`, `assertEquals`, `assertThrows`, ...), so `mvn test` should behave the same — **please confirm on your machine**.
* The 8 Vitest cases in `validation.test.js` were run under plain Node with a stand-in for `vitest` (same results expected from `npm test`).
* **Not run:** Spring Boot startup, the JDBC code against SQL Server, the SQL scripts, `npm install`/`vite build`, and anything in a browser. Scenario 22 (React error display) is covered only by the manual checklist.

## Automated scenarios (Java, `backend/src/test/java/parksmart/`)
Tests use `InMemoryParkingRepository` (behaves like the schema's unique rules, can simulate outages) and `MutableClock` (moves time forward). "Restart" = a new `ParkingService` on the same repository.

| # | Scenario | Test | Expected |
|---|---|---|---|
| 1 | Empty lot has 50 spaces | `ParkingServiceTest.emptyLotInitializesWith50Spaces`, `ParkingLotTest.emptyLotHasExactly50Spaces...` | 50 spaces; 4 ACCESSIBLE, 4 VIP, 6 EV, 36 STANDARD |
| 2 | Standard vehicle parks | `standardVehicleParksAndGridAndDatabaseReflectIt` | PARKED in R3C1 |
| 3 | Grid and database reflect it | same test | cell occupied; active session stored |
| 4 | Duplicate plate rejected | `duplicateActivePlateIsRejectedEvenWithDifferentCase` | 409 (`ConflictException`) |
| 5 | Hash lookup correct | `hashLookupAndLinearSearchAgree` | PARKED, method HASH_TABLE |
| 6 | Linear search finds same vehicle | same test | same space, 21 spaces inspected |
| 7 | Hash collisions handled | `VehicleHashTableTest.collisionsAreHandledByChaining` | 6 keys in 1 bucket all retrievable, removal mid-chain works |
| 8 | Checkout duration and fee | `checkoutCalculatesDurationAndFee`, `BillingServiceTest` | 90 min → 5400 s, 2 h, fee 200; 20→100, 60→100, 125→300 |
| 9 | No compatible space → queue | `vehicleWithNoCompatibleSpaceWaitsAndIsNotCharged` | WAITING, position 1, no entry time, no fee |
| 10 | Release admits waiting vehicle | `releasingASpaceAdmitsTheWaitingVehicle` | admitted; duration starts at 0 |
| 11 | Queue fairness | `queueSkipsIncompatibleVehiclesWithoutLosingTheirPlace` | skipped VIP keeps position 1 |
| 12 | Incompatible spaces never assigned | `standardVehiclesNeverReceiveReservedSpaces`, `eligibilityInformationIsRequired...` | standard car waits though 14 reserved spaces are free |
| 13 | Heap extracts lowest eligible score | `specialVehiclesGetTheirClosestDesignatedSpace...`, `ParkingMinHeapTest` | ACC→R1C1, VIP→R2C1, EV→R5C1, fallback to R3C1 |
| 14 | Heap order maintained | `extractsLowestScoreFirstAndKeepsHeapOrder`, `randomInsertsComeOutSorted` | `isValidHeap()` after every step |
| 15 | Unknown plate | `unknownPlateIsNotFound` | NOT_FOUND |
| 16 | Checkout of non-parked | `checkoutOfNonParkedVehicleIsRejected` | 404 unknown, 409 waiting, 400 blank |
| 17 | Parked vehicles restored | `parkedVehiclesAreRestoredAfterRestart` | same space and entry time |
| 18 | Waiting queue restored | `waitingQueueIsRestoredInOrderAfterRestart` | same order; new sequence numbers keep increasing |
| 19 | Database failure | `databaseFailureNeverReportsFalseSuccessOrChangesMemory`, `failedQueueSaveDoesNotLeaveAGhostInTheQueue`, `databaseFailureDuringAdmission...`, `serviceRecoversLazily...` | exception, memory unchanged |
| 20 | No double assignment | `ParkingLotTest.noSpaceCanHaveTwoActiveAssignments`, `noSpaceIsAssignedTwiceAndDashboardMatchesRealState` | rejected |
| 21 | Dashboard totals match | `noSpaceIsAssignedTwiceAndDashboardMatchesRealState` | occupied = parked = grid count = DB count |
| 22 | React validation/backend errors | manual checklist + `validation.test.js` | see below |

Also tested: queue wrap-around/full/empty, hash resize, heap tie-breaking, demo endpoints returning real results.

## Manual checklist (website; backend + SQL Server running)
1. **Dashboard** shows Total 50, Occupied 0, Available 50, Revenue 0, grid with ♿ ⚡ ★ squares and a legend. Click `R1C1`: details show ACCESSIBLE, available.
2. **Entry**: submit empty form → "License plate is required." (no request sent). Plate `ab#1` → format error. Category ACCESSIBLE with empty permit → permit error.
3. Enter `abc-123` STANDARD → PARKED in `R3C1`; grid square turns red with the plate; dashboard Occupied 1.
4. Enter `ABC-123` again → red backend message "already parked in space R3C1".
5. Enter an EV (`ev-1`) → `R5C1`; a VIP with code → `R2C1`; an ACCESSIBLE with permit → `R1C1`.
6. **FastSpot**: search `abc-123` → PARKED, space, duration, estimated fee, "Custom hash table (bucket x, 1 comparison)". Click "Demonstrate linear search" → 21 of 50 spaces inspected vs 1 comparison. Search `nope` → NOT_FOUND.
7. **Fill the standard spaces** (35 more standard cars, so all 36 are used; `abc-123` already holds one). Enter one more → WAITING position 1; **Queue** page lists it; FastSpot shows WAITING (not parked, no fee).
8. **Checkout** `abc-123` → receipt (plate, space, entry, exit, duration, rate 100, hours, fee ≥ 100). The waiting vehicle appears in the green "let waiting vehicle(s) in" box and takes R3C1; queue empties.
9. Checkout an unknown plate → red "No parked vehicle ...". Checkout a waiting plate → red "still waiting".
10. FastSpot on the checked-out plate → CHECKED_OUT with final fee. **Parking Management** lists the session in history.
11. **Restart test:** stop the backend (Ctrl+C), start it again, refresh: grid, queue and revenue are unchanged.
12. **Database-down test:** stop the SQL Server service, try an entry → red "database is unavailable ... Nothing was saved"; start SQL Server, retry → works without restarting the backend.
13. **Algorithms** page: every button returns steps; hash demo shows a COLLISION row; queue demo shows rejection when full and wrap-around; heap demo extracts 1, 3, 4, 5, 7, 9.
14. Resize the browser to phone width: the grid scrolls horizontally; the menu wraps.

## Billing spot-check without waiting
Edit a row in SQL: `UPDATE ParkingSessions SET EntryTime = DATEADD(MINUTE,-90,EntryTime) WHERE Status='ACTIVE' AND LicensePlate='ABC-123'`, **restart the backend** (so memory reloads it), then check out: fee should be 200.
