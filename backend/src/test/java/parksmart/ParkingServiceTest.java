package parksmart;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import parksmart.dto.Dtos.*;
import parksmart.exception.ConflictException;
import parksmart.exception.DatabaseException;
import parksmart.exception.NotFoundException;
import parksmart.exception.ValidationException;
import parksmart.service.BillingService;
import parksmart.service.ParkingService;
import parksmart.service.PriorityAllocationService;

class ParkingServiceTest {
    private InMemoryParkingRepository repo;
    private MutableClock clock;
    private ParkingService service;

    private ParkingService newService() {
        return new ParkingService(repo, new BillingService(100), new PriorityAllocationService(), clock, 20);
    }

    @BeforeEach
    void setUp() {
        repo = new InMemoryParkingRepository();
        clock = new MutableClock(Instant.parse("2026-03-01T10:00:00Z"));
        service = newService();
        service.recover();
    }

    private EntryResult park(String plate) { return service.enterVehicle(plate, "STANDARD", null); }

    private void fillStandardSpaces() {
        for (int i = 1; i <= 36; i++) assertEquals("PARKED", park("STD-" + i).status());
    }

    // 1
    @Test
    void emptyLotInitializesWith50Spaces() {
        GridView grid = service.grid();
        assertEquals(50, grid.spaces().size());
        assertEquals(5, grid.rows());
        assertEquals(10, grid.columns());
        DashboardView d = service.dashboard();
        assertEquals(50, d.totalSpaces());
        assertEquals(50, d.availableSpaces());
        assertEquals(0, d.occupiedSpaces());
        assertEquals(50, repo.spaceRows);          // all 50 space definitions were pushed to the database
    }

    // 2 + 3
    @Test
    void standardVehicleParksAndGridAndDatabaseReflectIt() {
        EntryResult r = park("abc-123");
        assertEquals("PARKED", r.status());
        assertEquals("ABC-123", r.licensePlate());
        assertEquals("R3C1", r.spaceId());          // closest STANDARD space (distance 3)
        SpaceView cell = service.grid().spaces().stream().filter(s -> s.id().equals("R3C1")).findFirst().get();
        assertTrue(cell.occupied());
        assertEquals("ABC-123", cell.licensePlate());
        assertEquals(1, repo.loadActiveVehicles().size());
        assertEquals("R3C1", repo.loadActiveVehicles().get(0).getSpaceId());
    }

    // 4
    @Test
    void duplicateActivePlateIsRejectedEvenWithDifferentCase() {
        park("ABC-123");
        assertThrows(ConflictException.class, () -> park("  abc-123 "));
        assertEquals(1, service.parkedCount());
    }

    // 5 + 6
    @Test
    void hashLookupAndLinearSearchAgree() {
        park("ABC-123");
        LookupResult hash = service.lookup("abc-123");
        assertEquals("PARKED", hash.status());
        assertEquals("HASH_TABLE", hash.method());
        assertEquals("R3C1", hash.spaceId());
        SearchComparison cmp = service.compareSearch("ABC-123");
        assertTrue(cmp.linearFound());
        assertTrue(cmp.hashFound());
        assertTrue(cmp.sameResult());
        assertEquals("R3C1", cmp.linearSpaceId());
        assertEquals(21, cmp.linearInspected());    // R3C1 is the 21st space in row-major order
        assertEquals(1, cmp.hashComparisons());
    }

    // 8
    @Test
    void checkoutCalculatesDurationAndFee() {
        park("ABC-123");
        clock.advance(Duration.ofMinutes(90));
        CheckoutResult r = service.checkout("ABC-123");
        assertEquals(5400, r.receipt().durationSeconds());
        assertEquals(2, r.receipt().billableHours());
        assertEquals(200, r.receipt().totalFee());
        assertEquals(100, r.receipt().hourlyRate());
        assertEquals("R3C1", r.receipt().spaceId());
        assertEquals(0, service.parkedCount());
        assertEquals(0, service.occupiedSpaceCount());
        assertEquals(200, service.dashboard().revenue());
    }

    @Test
    void shortStayIsChargedOneFullHour() {
        park("ABC-123");
        clock.advance(Duration.ofMinutes(20));
        assertEquals(100, service.checkout("ABC-123").receipt().totalFee());
    }

    // 9
    @Test
    void vehicleWithNoCompatibleSpaceWaitsAndIsNotCharged() {
        fillStandardSpaces();
        EntryResult r = park("LATE-1");
        assertEquals("WAITING", r.status());
        assertNull(r.spaceId());
        assertEquals(1, r.queuePosition());
        LookupResult l = service.lookup("LATE-1");
        assertEquals("WAITING", l.status());       // never reported as PARKED
        assertNull(l.entryTime());
        assertNull(l.estimatedFee());
        assertEquals(1, l.queuePosition());
        assertEquals(36, service.parkedCount());
        assertEquals(1, service.waitingCount());
        assertEquals(1, repo.loadWaitingVehicles().size());
    }

    // 10
    @Test
    void releasingASpaceAdmitsTheWaitingVehicle() {
        fillStandardSpaces();
        park("LATE-1");
        clock.advance(Duration.ofMinutes(30));
        CheckoutResult r = service.checkout("STD-1");
        assertEquals(1, r.admittedFromQueue().size());
        assertEquals("LATE-1", r.admittedFromQueue().get(0).licensePlate());
        assertEquals(0, service.waitingCount());
        LookupResult l = service.lookup("LATE-1");
        assertEquals("PARKED", l.status());
        assertEquals(0, l.durationSeconds());      // waiting time is NOT part of the parking duration
    }

    // 11 + 12
    @Test
    void queueSkipsIncompatibleVehiclesWithoutLosingTheirPlace() {
        fillStandardSpaces();
        for (int i = 1; i <= 4; i++) assertEquals("PARKED", service.enterVehicle("ACC-" + i, "ACCESSIBLE", "PERMIT-" + i).status());
        for (int i = 1; i <= 4; i++) assertEquals("PARKED", service.enterVehicle("VIP-" + i, "VIP", "CODE-" + i).status());
        for (int i = 1; i <= 6; i++) assertEquals("PARKED", service.enterVehicle("EV-" + i, "EV", null).status());
        assertEquals(50, service.occupiedSpaceCount());

        assertEquals("WAITING", service.enterVehicle("WAIT-VIP", "VIP", "CODE-9").status());   // position 1
        assertEquals("WAITING", service.enterVehicle("WAIT-EV", "EV", null).status());          // position 2
        assertEquals("WAITING", park("WAIT-STD").status());                                     // position 3

        // An EV space becomes free. The VIP at the head cannot use it, the EV behind it can.
        CheckoutResult r1 = service.checkout("EV-1");
        assertEquals(1, r1.admittedFromQueue().size());
        assertEquals("WAIT-EV", r1.admittedFromQueue().get(0).licensePlate());
        List<QueueEntryView> q = service.queueView();
        assertEquals(2, q.size());
        assertEquals("WAIT-VIP", q.get(0).licensePlate());   // kept its place at the front
        assertEquals("WAIT-STD", q.get(1).licensePlate());
        assertEquals(1, q.get(0).position());

        // A VIP space becomes free: the head of the queue (VIP) is admitted first.
        CheckoutResult r2 = service.checkout("VIP-1");
        assertEquals("WAIT-VIP", r2.admittedFromQueue().get(0).licensePlate());
        assertEquals(1, service.queueView().size());
        assertEquals("WAIT-STD", service.queueView().get(0).licensePlate());
    }

    @Test
    void standardVehiclesNeverReceiveReservedSpaces() {
        fillStandardSpaces();
        assertEquals("WAITING", park("EXTRA-1").status());   // 14 reserved spaces are free but not usable
        for (SpaceView s : service.grid().spaces()) {
            if (s.occupied() && !s.type().equals("STANDARD")) fail("Reserved space " + s.id() + " was given to a standard vehicle");
        }
    }

    // 13
    @Test
    void specialVehiclesGetTheirClosestDesignatedSpaceThenFallBackToStandard() {
        assertEquals("R1C1", service.enterVehicle("ACC-1", "ACCESSIBLE", "P-1").spaceId());
        assertEquals("R2C1", service.enterVehicle("VIP-1", "VIP", "C-1").spaceId());
        assertEquals("R5C1", service.enterVehicle("EV-1", "EV", null).spaceId());
        for (int i = 2; i <= 4; i++) service.enterVehicle("ACC-" + i, "ACCESSIBLE", "P-" + i);
        EntryResult fallback = service.enterVehicle("ACC-5", "ACCESSIBLE", "P-5");
        assertEquals("PARKED", fallback.status());
        assertEquals("R3C1", fallback.spaceId());             // all 4 accessible taken -> closest standard
        assertTrue(fallback.allocationNote().contains("standard"));
    }

    @Test
    void eligibilityInformationIsRequiredForAccessibleAndVip() {
        assertThrows(ValidationException.class, () -> service.enterVehicle("ACC-1", "ACCESSIBLE", "  "));
        assertThrows(ValidationException.class, () -> service.enterVehicle("VIP-1", "VIP", null));
        assertThrows(ValidationException.class, () -> service.enterVehicle("X-1", "TRUCK", null));
        assertThrows(ValidationException.class, () -> service.enterVehicle("", "STANDARD", null));
        assertThrows(ValidationException.class, () -> service.enterVehicle("bad!plate", "STANDARD", null));
        assertEquals(0, service.parkedCount());
    }

    // 15
    @Test
    void unknownPlateIsNotFound() {
        LookupResult l = service.lookup("NOPE-000");
        assertEquals("NOT_FOUND", l.status());
        assertNull(l.spaceId());
    }

    // 16
    @Test
    void checkoutOfNonParkedVehicleIsRejected() {
        assertThrows(NotFoundException.class, () -> service.checkout("GHOST-1"));
        fillStandardSpaces();
        park("WAIT-1");
        assertThrows(ConflictException.class, () -> service.checkout("WAIT-1"));   // waiting is not parked
        assertThrows(ValidationException.class, () -> service.checkout("  "));
    }

    @Test
    void checkedOutVehicleRemainsAvailableInHistory() {
        park("ABC-123");
        clock.advance(Duration.ofMinutes(61));
        service.checkout("ABC-123");
        LookupResult l = service.lookup("abc-123");
        assertEquals("CHECKED_OUT", l.status());
        assertEquals(200, l.finalFee());
        assertNotNull(l.exitTime());
        assertFalse(service.compareSearch("ABC-123").hashFound());   // the active mapping is gone
        assertEquals(1, service.history(10).size());
    }

    // 17
    @Test
    void parkedVehiclesAreRestoredAfterRestart() {
        park("ABC-123");
        service.enterVehicle("EV-1", "EV", null);
        LookupResult before = service.lookup("ABC-123");

        ParkingService restarted = newService();      // new empty memory, same database
        restarted.recover();
        LookupResult after = restarted.lookup("ABC-123");
        assertEquals("PARKED", after.status());
        assertEquals(before.spaceId(), after.spaceId());
        assertEquals(before.entryTime(), after.entryTime());
        assertEquals(2, restarted.parkedCount());
        assertEquals(2, restarted.occupiedSpaceCount());
        assertThrows(ConflictException.class, () -> restarted.enterVehicle("ABC-123", "STANDARD", null));
    }

    // 18
    @Test
    void waitingQueueIsRestoredInOrderAfterRestart() {
        fillStandardSpaces();
        park("W-1");                                     // waits (standard spaces are full)
        service.enterVehicle("W-2", "VIP", "CODE-1");   // parks in a free VIP space, so it does not wait
        park("W-3");                                     // waits
        ParkingService restarted = newService();
        restarted.recover();
        List<QueueEntryView> q = restarted.queueView();
        assertEquals(2, q.size());
        assertEquals("W-1", q.get(0).licensePlate());
        assertEquals("W-3", q.get(1).licensePlate());
        assertTrue(q.get(1).waitingSequence() > q.get(0).waitingSequence());
        restarted.enterVehicle("W-4", "STANDARD", null);
        List<QueueEntryView> q2 = restarted.queueView();
        assertEquals("W-4", q2.get(2).licensePlate());
        assertTrue(q2.get(2).waitingSequence() > q2.get(1).waitingSequence());   // sequence keeps increasing
    }

    // 19
    @Test
    void databaseFailureNeverReportsFalseSuccessOrChangesMemory() {
        repo.failAllWrites = true;
        assertThrows(DatabaseException.class, () -> park("ABC-123"));
        assertEquals(0, service.parkedCount());
        assertEquals(0, service.occupiedSpaceCount());
        assertEquals("NOT_FOUND", service.lookup("ABC-123").status());

        repo.failAllWrites = false;
        park("ABC-123");
        repo.failAllWrites = true;
        assertThrows(DatabaseException.class, () -> service.checkout("ABC-123"));
        assertEquals("PARKED", service.lookup("ABC-123").status());   // still parked: checkout did not commit
        assertEquals(1, service.occupiedSpaceCount());
    }

    @Test
    void failedQueueSaveDoesNotLeaveAGhostInTheQueue() {
        fillStandardSpaces();
        repo.failAllWrites = true;
        assertThrows(DatabaseException.class, () -> park("LATE-1"));
        assertEquals(0, service.waitingCount());
    }

    @Test
    void databaseFailureDuringAdmissionKeepsVehicleWaitingAndCheckoutStillSucceeds() {
        fillStandardSpaces();
        park("LATE-1");
        repo.failAdmissionsOnly = true;
        clock.advance(Duration.ofMinutes(10));
        CheckoutResult r = service.checkout("STD-1");
        assertEquals(100, r.receipt().totalFee());          // the checkout itself still succeeded
        assertEquals(0, r.admittedFromQueue().size());
        assertEquals(1, r.warnings().size());
        assertEquals(1, service.waitingCount());
        assertEquals("WAITING", service.lookup("LATE-1").status());
        repo.failAdmissionsOnly = false;
        park("NEXT-1");                                  // fairness safety net admits LATE-1 first
        assertEquals("PARKED", service.lookup("LATE-1").status());
    }

    @Test
    void serviceRecoversLazilyIfDatabaseWasDownAtStartup() {
        repo.failAllWrites = true;
        ParkingService late = newService();
        assertThrows(DatabaseException.class, late::dashboard);
        repo.failAllWrites = false;
        assertEquals(50, late.dashboard().totalSpaces());
    }

    // 20 + 21
    @Test
    void noSpaceIsAssignedTwiceAndDashboardMatchesRealState() {
        for (int i = 1; i <= 41; i++) park("CAR-" + i);   // 36 fit in standard spaces, 5 must wait
        service.checkout("CAR-3");
        service.checkout("CAR-9");
        DashboardView d = service.dashboard();
        long occupiedInGrid = service.grid().spaces().stream().filter(SpaceView::occupied).count();
        long distinctSpaces = service.grid().spaces().stream().filter(SpaceView::occupied).map(SpaceView::id).distinct().count();
        assertEquals(occupiedInGrid, d.occupiedSpaces());
        assertEquals(distinctSpaces, occupiedInGrid);
        assertEquals(d.parkedVehicles(), d.occupiedSpaces());
        assertEquals(50 - d.occupiedSpaces(), d.availableSpaces());
        assertEquals(service.queueView().size(), d.waitingVehicles());
        assertEquals(repo.loadActiveVehicles().size(), d.parkedVehicles());
        assertEquals(repo.loadWaitingVehicles().size(), d.waitingVehicles());
    }
}
