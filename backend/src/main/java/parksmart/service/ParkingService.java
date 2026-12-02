package parksmart.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import parksmart.dto.Dtos.*;
import parksmart.exception.ConflictException;
import parksmart.exception.DatabaseException;
import parksmart.exception.NotFoundException;
import parksmart.exception.ValidationException;
import parksmart.model.ParkingSession;
import parksmart.model.ParkingSpace;
import parksmart.model.SpaceType;
import parksmart.model.Vehicle;
import parksmart.model.VehicleCategory;
import parksmart.model.VehicleStatus;
import parksmart.repository.ParkingRepository;
import parksmart.structures.ParkingLot;
import parksmart.structures.VehicleHashTable;
import parksmart.structures.VehicleQueue;

/**
 * All parking business logic. It owns the in-memory structures:
 *   lot    - the 5x10 two-dimensional array
 *   active - the custom hash table (plate -> parked vehicle)
 *   queue  - the custom FIFO waiting queue
 *
 * GOLDEN RULE: write to the database FIRST; change memory ONLY after the transaction committed.
 * If the database fails, an exception is thrown and memory is untouched, so memory and database
 * can never disagree about who is parked.
 *
 * Every public method is synchronized, so two web requests can never change the structures at once.
 * This class has no Spring annotations on purpose: it is plain Java and easy to unit test.
 */
public class ParkingService {
    private static final System.Logger LOG = System.getLogger("parksmart.ParkingService");
    private static final Pattern PLATE_PATTERN = Pattern.compile("^[A-Z0-9][A-Z0-9 -]{1,14}$");

    private final ParkingRepository repository;
    private final BillingService billing;
    private final PriorityAllocationService allocation;
    private final Clock clock;
    private final int queueCapacity;

    private ParkingLot lot;
    private VehicleHashTable active;
    private VehicleQueue queue;
    private long nextQueueSequence = 1;
    private boolean initialized = false;

    public ParkingService(ParkingRepository repository, BillingService billing,
                          PriorityAllocationService allocation, Clock clock, int queueCapacity) {
        this.repository = repository;
        this.billing = billing;
        this.allocation = allocation;
        this.clock = clock;
        this.queueCapacity = queueCapacity;
        this.lot = new ParkingLot();
        this.active = new VehicleHashTable();
        this.queue = new VehicleQueue(queueCapacity);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);   // SQL Server DATETIME2(3) precision
    }

    // ------------------------------------------------------------------ recovery

    /**
     * RECOVERY: rebuilds the array, hash table and queue from the database.
     * New structures are built in local variables and swapped in only when everything loaded,
     * so a failed recovery leaves the old state untouched.
     */
    public synchronized void recover() {
        ParkingLot newLot = new ParkingLot();
        repository.initializeSpaces(newLot.allSpaces());

        VehicleHashTable newActive = new VehicleHashTable();
        for (Vehicle v : repository.loadActiveVehicles()) {
            ParkingSpace space = newLot.getSpaceById(v.getSpaceId());
            newLot.assign(space.getRow(), space.getCol(), v);
            v.setStatus(VehicleStatus.PARKED);
            newActive.put(v.getLicensePlate(), v);
        }

        VehicleQueue newQueue = new VehicleQueue(queueCapacity);
        for (Vehicle v : repository.loadWaitingVehicles()) {   // already ordered by sequence
            v.setStatus(VehicleStatus.WAITING);
            newQueue.enqueue(v);
        }

        long maxSeq = repository.maxQueueSequence();
        this.lot = newLot;
        this.active = newActive;
        this.queue = newQueue;
        this.nextQueueSequence = maxSeq + 1;
        this.initialized = true;
        LOG.log(System.Logger.Level.INFO, "Recovered {0} parked and {1} waiting vehicles.",
                newActive.size(), newQueue.size());
    }

    private void ensureInitialized() {
        if (!initialized) recover();   // retries if the database was down at startup
    }

    // ------------------------------------------------------------------ entry

    public synchronized EntryResult enterVehicle(String rawPlate, String rawCategory, String eligibilityInfo) {
        ensureInitialized();
        String plate = validatePlate(rawPlate);
        VehicleCategory category;
        try {
            category = VehicleCategory.parse(rawCategory);
        } catch (IllegalArgumentException e) {
            throw new ValidationException(e.getMessage());
        }
        String info = eligibilityInfo == null ? null : eligibilityInfo.trim();
        if (info != null && info.isEmpty()) info = null;
        if (category.needsEligibilityInfo() && info == null) {
            throw new ValidationException(category == VehicleCategory.ACCESSIBLE
                    ? "An accessibility permit number is required for ACCESSIBLE vehicles."
                    : "A membership code is required for VIP vehicles.");
        }
        if (info != null && info.length() > 100) {
            throw new ValidationException("Eligibility information must be at most 100 characters.");
        }

        // Duplicate check: hash table (parked) and queue (waiting).
        Vehicle existing = active.get(plate);
        if (existing != null) {
            throw new ConflictException("Vehicle " + plate + " is already parked in space " + existing.getSpaceId() + ".");
        }
        int waitingPos = queue.positionOf(plate);
        if (waitingPos != -1) {
            throw new ConflictException("Vehicle " + plate + " is already waiting (queue position " + waitingPos + ").");
        }

        // Fairness safety net: make sure nobody who is already waiting could take a free space first.
        if (!queue.isEmpty()) admitWaitingVehicles(new ArrayList<>());

        Vehicle vehicle = new Vehicle(plate, category, info);
        vehicle.setArrivalTime(now());
        Optional<ParkingSpace> chosen = allocation.selectSpace(lot, vehicle);

        if (chosen.isPresent()) {
            ParkingSpace space = chosen.get();
            LocalDateTime entry = now();
            repository.saveEntry(vehicle, space.getId(), entry, billing.getHourlyRate());   // 1) database first
            parkInMemory(vehicle, space, entry);                                             // 2) then memory
            return new EntryResult("PARKED", "Vehicle parked in space " + space.getId() + ".", plate,
                    category.name(), space.getId(), space.getRow() + 1, space.getCol() + 1, entry, null,
                    describeAllocation(category, space));
        }

        if (queue.isFull()) {
            throw new ConflictException("No compatible space is free and the waiting queue is full. Please try later.");
        }
        vehicle.setWaitingSequence(nextQueueSequence);
        repository.saveWaiting(vehicle);                                                     // database first
        nextQueueSequence++;
        vehicle.setStatus(VehicleStatus.WAITING);
        queue.enqueue(vehicle);                                                              // then memory
        return new EntryResult("WAITING",
                "No compatible space is free. Vehicle " + plate + " is waiting at position " + queue.size() + ". Fees start only when it parks.",
                plate, category.name(), null, null, null, null, queue.size(), null);
    }

    private void parkInMemory(Vehicle vehicle, ParkingSpace space, LocalDateTime entry) {
        lot.assign(space.getRow(), space.getCol(), vehicle);
        vehicle.setStatus(VehicleStatus.PARKED);
        vehicle.setEntryTime(entry);
        vehicle.setSpaceId(space.getId());
        active.put(vehicle.getLicensePlate(), vehicle);
    }

    private String describeAllocation(VehicleCategory category, ParkingSpace space) {
        if (category == VehicleCategory.STANDARD) return "Closest free standard space chosen by the min-heap.";
        if (space.getType() == category.getDesignatedSpaceType()) {
            return "Closest free " + space.getType() + " space chosen by the min-heap.";
        }
        return "No " + category.getDesignatedSpaceType() + " space was free, so the closest standard space was used.";
    }

    // ------------------------------------------------------------------ checkout

    public synchronized CheckoutResult checkout(String rawPlate) {
        ensureInitialized();
        String plate = Vehicle.normalizePlate(rawPlate);
        if (plate.isEmpty()) throw new ValidationException("License plate is required.");

        Vehicle vehicle = active.get(plate);                    // hash-table lookup
        if (vehicle == null) {
            if (queue.contains(plate)) {
                throw new ConflictException("Vehicle " + plate + " is still waiting and has not parked, so it cannot check out.");
            }
            throw new NotFoundException("No parked vehicle with license plate " + plate + " was found.");
        }

        LocalDateTime exit = now();
        Duration parked = Duration.between(vehicle.getEntryTime(), exit);
        if (parked.isNegative()) parked = Duration.ZERO;        // protects against clock changes
        long hours = billing.calculateBillableHours(parked);
        long fee = billing.calculateFee(parked);

        repository.saveCheckout(plate, exit, parked.getSeconds(), fee);   // database first

        ParkingSpace space = lot.getSpaceById(vehicle.getSpaceId());       // then memory
        lot.release(space.getRow(), space.getCol());
        active.remove(plate);
        vehicle.setStatus(VehicleStatus.CHECKED_OUT);

        Receipt receipt = new Receipt(plate, vehicle.getCategory().name(), space.getId(), vehicle.getEntryTime(),
                exit, parked.getSeconds(), BillingService.formatDuration(parked),
                billing.getHourlyRate(), hours, fee);

        List<String> warnings = new ArrayList<>();
        List<AdmissionView> admitted = admitWaitingVehicles(warnings);
        return new CheckoutResult(receipt, admitted, warnings);
    }

    /**
     * QUEUE POLICY ("first eligible vehicle, FIFO preserved"):
     * Go through the queue once from the front. Each vehicle is dequeued and, if a compatible free
     * space exists, admitted; otherwise it is enqueued again at the back. After one full pass every
     * skipped vehicle is back in its ORIGINAL relative order, so nobody loses their place.
     * A vehicle further back is admitted before an earlier one only when the earlier one cannot use
     * any free space (it is incompatible), never because of a preference.
     * Database commit happens before each admission is applied to memory; if the database fails,
     * the remaining vehicles simply stay in the queue.
     */
    private List<AdmissionView> admitWaitingVehicles(List<String> warnings) {
        List<AdmissionView> admitted = new ArrayList<>();
        int passLength = queue.size();
        boolean stopAdmitting = false;
        for (int i = 0; i < passLength; i++) {
            Vehicle v = queue.dequeue();
            boolean admittedNow = false;
            if (!stopAdmitting) {
                Optional<ParkingSpace> chosen = allocation.selectSpace(lot, v);
                if (chosen.isPresent()) {
                    ParkingSpace space = chosen.get();
                    LocalDateTime entry = now();
                    try {
                        repository.saveAdmission(v, space.getId(), entry, billing.getHourlyRate());
                        parkInMemory(v, space, entry);
                        admitted.add(new AdmissionView(v.getLicensePlate(), v.getCategory().name(), space.getId(), entry));
                        admittedNow = true;
                    } catch (DatabaseException e) {
                        LOG.log(System.Logger.Level.ERROR, "Could not admit " + v.getLicensePlate(), e);
                        warnings.add("Could not admit waiting vehicle " + v.getLicensePlate()
                                + " because of a database error. It stays in the queue.");
                        stopAdmitting = true;
                    }
                }
            }
            if (!admittedNow) queue.enqueue(v);   // goes back to the rear; order of skipped vehicles is preserved
        }
        return admitted;
    }

    // ------------------------------------------------------------------ lookup

    /** FastSpot lookup. Uses the custom hash table for parked vehicles. */
    public synchronized LookupResult lookup(String rawPlate) {
        ensureInitialized();
        String plate = Vehicle.normalizePlate(rawPlate);
        if (plate.isEmpty()) throw new ValidationException("License plate is required.");

        VehicleHashTable.LookupStats stats = active.lookup(plate);
        if (stats.found()) {
            Vehicle v = stats.value();
            ParkingSpace space = lot.getSpaceById(v.getSpaceId());
            Duration d = Duration.between(v.getEntryTime(), now());
            if (d.isNegative()) d = Duration.ZERO;
            return new LookupResult("PARKED", "HASH_TABLE", plate, v.getCategory().name(), space.getId(),
                    space.getRow() + 1, space.getCol() + 1, v.getEntryTime(), d.getSeconds(),
                    BillingService.formatDuration(d), billing.calculateFee(d), null, v.getArrivalTime(),
                    null, null, stats.bucketIndex(), stats.comparisons(),
                    "Vehicle is parked in space " + space.getId() + ".");
        }

        int pos = queue.positionOf(plate);
        if (pos != -1) {
            Vehicle v = queue.toArray()[pos - 1];
            return new LookupResult("WAITING", "HASH_TABLE", plate, v.getCategory().name(), null, null, null,
                    null, null, null, null, pos, v.getArrivalTime(), null, null,
                    stats.bucketIndex(), stats.comparisons(),
                    "Vehicle is waiting outside at queue position " + pos + ". It is not parked and no fee is running.");
        }

        Optional<ParkingSession> last = repository.findLastCompletedSession(plate);
        if (last.isPresent()) {
            ParkingSession s = last.get();
            ParkingSpace space = lot.getSpaceById(s.spaceId());
            return new LookupResult("CHECKED_OUT", "DATABASE_HISTORY", plate, s.category(), s.spaceId(),
                    space.getRow() + 1, space.getCol() + 1, s.entryTime(),
                    s.durationSeconds(), BillingService.formatDuration(Duration.ofSeconds(s.durationSeconds())),
                    null, null, null, s.exitTime(), s.totalFee(),
                    stats.bucketIndex(), stats.comparisons(),
                    "Vehicle has checked out. Showing its most recent completed session.");
        }

        return new LookupResult("NOT_FOUND", "HASH_TABLE", plate, null, null, null, null, null, null, null,
                null, null, null, null, null, stats.bucketIndex(), stats.comparisons(),
                "No parked, waiting or completed record exists for " + plate + ".");
    }

    /** Runs linear search (grid scan) and hash lookup side by side so students can compare them. */
    public synchronized SearchComparison compareSearch(String rawPlate) {
        ensureInitialized();
        String plate = Vehicle.normalizePlate(rawPlate);
        if (plate.isEmpty()) throw new ValidationException("License plate is required.");

        ParkingLot.SearchResult linear = lot.linearSearch(plate);
        VehicleHashTable.LookupStats hash = active.lookup(plate);

        String linearSpace = linear.found() ? linear.space().getId() : null;
        String hashSpace = hash.found() ? hash.value().getSpaceId() : null;
        boolean same = linear.found() == hash.found()
                && (linearSpace == null || linearSpace.equals(hashSpace));
        String note;
        if (linear.found()) {
            note = "Linear search inspected " + linear.inspected() + " of " + lot.totalSpaces()
                    + " spaces; the hash table needed " + hash.comparisons() + " key comparison(s).";
        } else if (queue.contains(plate)) {
            note = "Not parked: this vehicle is waiting in the queue, so neither search finds it in the lot.";
        } else {
            note = "Not parked. Linear search had to inspect all " + linear.inspected() + " spaces to be sure.";
        }
        return new SearchComparison(plate, linear.found(), linear.inspected(), lot.totalSpaces(), linearSpace,
                hash.found(), hash.bucketIndex(), hash.comparisons(), hashSpace, same, note);
    }

    // ------------------------------------------------------------------ views

    public synchronized DashboardView dashboard() {
        ensureInitialized();
        Map<String, Integer> occupiedByType = new LinkedHashMap<>();
        Map<String, Integer> totalByType = new LinkedHashMap<>();
        EnumMap<SpaceType, Integer> occ = new EnumMap<>(SpaceType.class);
        EnumMap<SpaceType, Integer> tot = new EnumMap<>(SpaceType.class);
        for (ParkingSpace s : lot.allSpaces()) {
            tot.merge(s.getType(), 1, Integer::sum);
            if (!s.isAvailable()) occ.merge(s.getType(), 1, Integer::sum);
        }
        for (SpaceType t : SpaceType.values()) {
            occupiedByType.put(t.name(), occ.getOrDefault(t, 0));
            totalByType.put(t.name(), tot.getOrDefault(t, 0));
        }
        long revenue = repository.totalRevenue();
        return new DashboardView(lot.totalSpaces(), lot.countOccupied(), lot.countAvailable(),
                active.size(), queue.size(), revenue, billing.getHourlyRate(), occupiedByType, totalByType);
    }

    public synchronized GridView grid() {
        ensureInitialized();
        List<SpaceView> views = new ArrayList<>();
        for (ParkingSpace s : lot.allSpaces()) {
            Vehicle v = s.getOccupant();
            views.add(new SpaceView(s.getId(), s.getRow() + 1, s.getCol() + 1, s.getType().name(),
                    s.getPriorityScore(), v != null, s.getAssignedPlate(),
                    v == null ? null : v.getCategory().name(), v == null ? null : v.getEntryTime()));
        }
        return new GridView(ParkingLot.ROWS, ParkingLot.COLS, views);
    }

    public synchronized List<QueueEntryView> queueView() {
        ensureInitialized();
        List<QueueEntryView> list = new ArrayList<>();
        int position = 1;
        for (Vehicle v : queue.toArray()) {
            list.add(new QueueEntryView(position++, v.getLicensePlate(), v.getCategory().name(),
                    v.getArrivalTime(), "WAITING", v.getWaitingSequence()));
        }
        return list;
    }

    public synchronized List<ParkingSession> history(int limit) {
        ensureInitialized();
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return repository.findHistory(safeLimit);
    }

    // ------------------------------------------------------------------ helpers

    private String validatePlate(String raw) {
        String plate = Vehicle.normalizePlate(raw);
        if (plate.isEmpty()) throw new ValidationException("License plate is required.");
        if (!PLATE_PATTERN.matcher(plate).matches()) {
            throw new ValidationException("License plate must be 2-15 characters: letters, digits, spaces or hyphens.");
        }
        return plate;
    }

    /** For tests/diagnostics: counts that must always agree. */
    public synchronized int parkedCount() { return active.size(); }
    public synchronized int occupiedSpaceCount() { return lot.countOccupied(); }
    public synchronized int waitingCount() { return queue.size(); }
}
