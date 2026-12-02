package parksmart;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import parksmart.exception.DatabaseException;
import parksmart.model.ParkingSession;
import parksmart.model.ParkingSpace;
import parksmart.model.Vehicle;
import parksmart.model.VehicleCategory;
import parksmart.repository.ParkingRepository;

/**
 * Test double that behaves like the SQL Server schema: it enforces the same "one ACTIVE session per
 * plate / per space" rules and can be told to fail, to simulate a database outage.
 * "Restarting the application" in a test = creating a new ParkingService on the SAME repository object.
 */
public class InMemoryParkingRepository implements ParkingRepository {
    static class SessionRow {
        long id; String plate; String category; String info; String spaceId;
        LocalDateTime entry, exit; Long durationSeconds; long rate; Long fee; String status;
    }
    static class WaitRow {
        String plate; String category; String info; long sequence; LocalDateTime arrival; String status;
    }

    final List<SessionRow> sessions = new ArrayList<>();
    final List<WaitRow> waiting = new ArrayList<>();
    int spaceRows = 0;
    boolean failAllWrites = false;
    boolean failAdmissionsOnly = false;
    private long nextId = 1;

    private void checkWrite() {
        if (failAllWrites) throw new DatabaseException("Simulated database outage.", new RuntimeException("down"));
    }

    @Override public void initializeSpaces(List<ParkingSpace> spaces) {
        if (failAllWrites) throw new DatabaseException("Simulated database outage.", new RuntimeException("down"));
        spaceRows = spaces.size();
    }

    @Override public List<Vehicle> loadActiveVehicles() {
        List<Vehicle> list = new ArrayList<>();
        for (SessionRow s : sessions) {
            if (!s.status.equals("ACTIVE")) continue;
            Vehicle v = new Vehicle(s.plate, VehicleCategory.valueOf(s.category), s.info);
            v.setSpaceId(s.spaceId);
            v.setEntryTime(s.entry);
            v.setArrivalTime(s.entry);
            list.add(v);
        }
        return list;
    }

    @Override public List<Vehicle> loadWaitingVehicles() {
        List<WaitRow> rows = new ArrayList<>();
        for (WaitRow w : waiting) if (w.status.equals("WAITING")) rows.add(w);
        rows.sort(Comparator.comparingLong(w -> w.sequence));
        List<Vehicle> list = new ArrayList<>();
        for (WaitRow w : rows) {
            Vehicle v = new Vehicle(w.plate, VehicleCategory.valueOf(w.category), w.info);
            v.setWaitingSequence(w.sequence);
            v.setArrivalTime(w.arrival);
            list.add(v);
        }
        return list;
    }

    @Override public long maxQueueSequence() {
        long max = 0;
        for (WaitRow w : waiting) max = Math.max(max, w.sequence);
        return max;
    }

    private void insertActive(Vehicle v, String spaceId, LocalDateTime entry, long rate) {
        for (SessionRow s : sessions) {
            if (s.status.equals("ACTIVE") && (s.plate.equals(v.getLicensePlate()) || s.spaceId.equals(spaceId))) {
                throw new DatabaseException("Unique constraint violated (active session already exists).", new RuntimeException("dup"));
            }
        }
        SessionRow row = new SessionRow();
        row.id = nextId++; row.plate = v.getLicensePlate(); row.category = v.getCategory().name();
        row.info = v.getEligibilityInfo(); row.spaceId = spaceId; row.entry = entry; row.rate = rate; row.status = "ACTIVE";
        sessions.add(row);
    }

    @Override public void saveEntry(Vehicle v, String spaceId, LocalDateTime entry, long rate) {
        checkWrite();
        insertActive(v, spaceId, entry, rate);
    }

    @Override public void saveWaiting(Vehicle v) {
        checkWrite();
        WaitRow w = new WaitRow();
        w.plate = v.getLicensePlate(); w.category = v.getCategory().name(); w.info = v.getEligibilityInfo();
        w.sequence = v.getWaitingSequence(); w.arrival = v.getArrivalTime(); w.status = "WAITING";
        waiting.add(w);
    }

    @Override public void saveAdmission(Vehicle v, String spaceId, LocalDateTime entry, long rate) {
        checkWrite();
        if (failAdmissionsOnly) throw new DatabaseException("Simulated failure during admission.", new RuntimeException("down"));
        for (WaitRow w : waiting) {
            if (w.plate.equals(v.getLicensePlate()) && w.status.equals("WAITING")) { w.status = "ADMITTED"; break; }
        }
        insertActive(v, spaceId, entry, rate);
    }

    @Override public void saveCheckout(String plate, LocalDateTime exit, long durationSeconds, long fee) {
        checkWrite();
        for (SessionRow s : sessions) {
            if (s.plate.equals(plate) && s.status.equals("ACTIVE")) {
                s.exit = exit; s.durationSeconds = durationSeconds; s.fee = fee; s.status = "COMPLETED";
                return;
            }
        }
        throw new DatabaseException("No active session to complete.", new RuntimeException("missing"));
    }

    private ParkingSession toSession(SessionRow s) {
        return new ParkingSession(s.id, s.plate, s.category, s.spaceId, s.entry, s.exit, s.durationSeconds, s.rate, s.fee, s.status);
    }

    @Override public Optional<ParkingSession> findLastCompletedSession(String plate) {
        SessionRow best = null;
        for (SessionRow s : sessions) {
            if (s.plate.equals(plate) && s.status.equals("COMPLETED") && (best == null || s.exit.isAfter(best.exit))) best = s;
        }
        return Optional.ofNullable(best == null ? null : toSession(best));
    }

    @Override public List<ParkingSession> findHistory(int limit) {
        List<ParkingSession> list = new ArrayList<>();
        for (int i = sessions.size() - 1; i >= 0 && list.size() < limit; i--) list.add(toSession(sessions.get(i)));
        return list;
    }

    @Override public long totalRevenue() {
        long sum = 0;
        for (SessionRow s : sessions) if (s.status.equals("COMPLETED")) sum += s.fee;
        return sum;
    }
}
