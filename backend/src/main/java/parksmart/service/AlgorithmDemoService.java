package parksmart.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import parksmart.model.ParkingSpace;
import parksmart.model.Vehicle;
import parksmart.model.VehicleCategory;
import parksmart.structures.ParkingLot;
import parksmart.structures.ParkingMinHeap;
import parksmart.structures.VehicleHashTable;
import parksmart.structures.VehicleQueue;

/**
 * Runs the REAL Java data structures inside private "sandbox" instances and records what happened.
 * The sandbox never touches the live parking lot or the database. Every number returned here
 * comes from actually executing ParkingLot, VehicleQueue, VehicleHashTable and ParkingMinHeap.
 */
public class AlgorithmDemoService {
    private static final String MODE = "SANDBOX: real Java classes running on separate demo instances (the live lot is not changed)";

    private final PriorityAllocationService allocation;

    public AlgorithmDemoService(PriorityAllocationService allocation) {
        this.allocation = allocation;
    }

    private static Map<String, Object> step(String operation, String result, Map<String, Object> state) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("operation", operation);
        m.put("result", result);
        m.put("state", state);
        return m;
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static Vehicle car(String plate, VehicleCategory cat) {
        return new Vehicle(plate, cat, null);
    }

    // ---------------------------------------------------------------- array

    public Map<String, Object> arrayDemo() {
        ParkingLot lot = new ParkingLot();
        List<Map<String, Object>> steps = new ArrayList<>();
        ParkingSpace a = lot.getSpace(0, 0);
        steps.add(step("parkingGrid[0][0]", a.getId() + " type=" + a.getType() + " score=" + a.getPriorityScore(), map()));
        ParkingSpace b = lot.getSpace(4, 9);
        steps.add(step("parkingGrid[4][9]", b.getId() + " type=" + b.getType() + " score=" + b.getPriorityScore(), map()));
        lot.assign(2, 3, car("DEMO-1", VehicleCategory.STANDARD));
        steps.add(step("assign(2, 3, DEMO-1)", "R3C4 now holds " + lot.getSpace(2, 3).getAssignedPlate(),
                map("occupied", lot.countOccupied(), "available", lot.countAvailable())));
        String dup;
        try {
            lot.assign(2, 3, car("DEMO-2", VehicleCategory.STANDARD));
            dup = "UNEXPECTED: duplicate assignment succeeded";
        } catch (IllegalStateException e) {
            dup = "Rejected: " + e.getMessage();
        }
        steps.add(step("assign(2, 3, DEMO-2) again", dup, map("occupied", lot.countOccupied())));
        String bad;
        try {
            lot.getSpace(5, 0);
            bad = "UNEXPECTED: accepted";
        } catch (IllegalArgumentException e) {
            bad = "Rejected: " + e.getMessage();
        }
        steps.add(step("getSpace(5, 0)", bad, map()));
        lot.release(2, 3);
        steps.add(step("release(2, 3)", "R3C4 is free again", map("occupied", lot.countOccupied(), "available", lot.countAvailable())));
        return map("title", "Two-dimensional array", "mode", MODE, "complexity",
                "getSpace/assign/release: O(1) because the address of [r][c] is computed directly from the indexes; counting with the stored counter is O(1).",
                "steps", steps);
    }

    // ---------------------------------------------------------------- queue

    private static Map<String, Object> queueState(VehicleQueue q) {
        List<String> names = new ArrayList<>();
        for (Vehicle v : q.toArray()) names.add(v.getLicensePlate());
        return map("front", q.getFront(), "rear", q.getRear(), "size", q.size(), "capacity", q.capacity(), "contents(front to back)", names);
    }

    public Map<String, Object> queueDemo() {
        VehicleQueue q = new VehicleQueue(4);
        List<Map<String, Object>> steps = new ArrayList<>();
        for (String p : new String[]{"AAA-1", "BBB-2", "CCC-3", "DDD-4"}) {
            q.enqueue(car(p, VehicleCategory.STANDARD));
            steps.add(step("enqueue(" + p + ")", "added", queueState(q)));
        }
        String full;
        try {
            q.enqueue(car("EEE-5", VehicleCategory.STANDARD));
            full = "UNEXPECTED: accepted";
        } catch (IllegalStateException e) {
            full = "Rejected: " + e.getMessage();
        }
        steps.add(step("enqueue(EEE-5) when full", full, queueState(q)));
        steps.add(step("peek()", q.peek().getLicensePlate() + " is at the front (not removed)", queueState(q)));
        steps.add(step("dequeue()", q.dequeue().getLicensePlate() + " removed (FIFO: first in, first out)", queueState(q)));
        q.enqueue(car("EEE-5", VehicleCategory.STANDARD));
        steps.add(step("enqueue(EEE-5)", "added; rear wrapped around to index 0 (circular array)", queueState(q)));
        steps.add(step("dequeue()", q.dequeue().getLicensePlate() + " removed", queueState(q)));
        while (!q.isEmpty()) q.dequeue();
        String empty;
        try {
            q.dequeue();
            empty = "UNEXPECTED: returned something";
        } catch (java.util.NoSuchElementException e) {
            empty = "Rejected: " + e.getMessage();
        }
        steps.add(step("dequeue() on empty queue", empty, queueState(q)));
        return map("title", "Custom circular-array FIFO queue", "mode", MODE,
                "complexity", "enqueue, dequeue, peek, isEmpty, size: all O(1).", "steps", steps);
    }

    // ---------------------------------------------------------------- hash table

    public Map<String, Object> hashDemo() {
        VehicleHashTable table = new VehicleHashTable(5, false);   // 5 buckets, no resizing
        List<Map<String, Object>> steps = new ArrayList<>();
        String[] plates = {"ABC-111", "XYZ-222", "KLM-333", "PQR-444", "DEF-555", "GHI-666"};
        steps.add(step("normalize(\"  abc-111 \")", "\"" + VehicleHashTable.normalize("  abc-111 ") + "\"", map()));
        for (String p : plates) {
            int before = table.collisionCount();
            int bucket = table.bucketIndexOf(p);
            table.put(p, car(p, VehicleCategory.STANDARD));
            boolean collided = table.collisionCount() > before;
            steps.add(step("put(" + p + ")", "hash -> bucket " + bucket + (collided ? "  ** COLLISION: chained after an existing key **" : ""),
                    map("size", table.size(), "collisions", table.collisionCount(), "buckets", table.bucketContents())));
        }
        VehicleHashTable.LookupStats hit = table.lookup("def-555");
        steps.add(step("get(\"def-555\")", "found in bucket " + hit.bucketIndex() + " after " + hit.comparisons() + " comparison(s)", map()));
        VehicleHashTable.LookupStats miss = table.lookup("NOPE-000");
        steps.add(step("get(\"NOPE-000\")", "not found; bucket " + miss.bucketIndex() + " checked with " + miss.comparisons() + " comparison(s)", map()));
        steps.add(step("containsKey(\"KLM-333\")", String.valueOf(table.containsKey("KLM-333")), map()));
        table.remove("KLM-333");
        steps.add(step("remove(\"KLM-333\")", "removed", map("size", table.size(), "buckets", table.bucketContents())));
        steps.add(step("containsKey(\"KLM-333\")", String.valueOf(table.containsKey("KLM-333")), map()));
        return map("title", "Custom hash table (separate chaining)", "mode", MODE,
                "note", "6 keys into 5 buckets must collide (pigeonhole principle), so this demo always shows chaining.",
                "complexity", "put/get/remove: average O(1); worst case O(n) if every key lands in one bucket.", "steps", steps);
    }

    // ---------------------------------------------------------------- linear search

    public Map<String, Object> linearSearchDemo() {
        ParkingLot lot = new ParkingLot();
        lot.assign(0, 0, car("FIRST-1", VehicleCategory.STANDARD));
        lot.assign(2, 4, car("MIDDLE-2", VehicleCategory.STANDARD));
        lot.assign(4, 9, car("LAST-3", VehicleCategory.STANDARD));
        List<Map<String, Object>> steps = new ArrayList<>();
        for (String p : new String[]{"first-1", "MIDDLE-2", "LAST-3", "MISSING-9"}) {
            ParkingLot.SearchResult r = lot.linearSearch(p);
            steps.add(step("linearSearch(\"" + p + "\")",
                    r.found() ? "FOUND in " + r.space().getId() + " after inspecting " + r.inspected() + " space(s)"
                              : "NOT FOUND after inspecting " + r.inspected() + " space(s)", map()));
        }
        return map("title", "Linear search over the parking grid", "mode", MODE,
                "note", "Sandbox lot with vehicles in R1C1, R3C5 and R5C10. The search walks row by row.",
                "complexity", "O(N): worst case (last space or not present) inspects all N = 50 spaces.", "steps", steps);
    }

    // ---------------------------------------------------------------- heap

    public Map<String, Object> heapDemo() {
        ParkingLot lot = new ParkingLot();
        ParkingMinHeap heap = new ParkingMinHeap(4);
        List<Map<String, Object>> steps = new ArrayList<>();
        int[][] picks = {{2, 5, 7}, {0, 1, 3}, {3, 3, 9}, {0, 0, 1}, {1, 4, 5}, {2, 0, 4}};   // row, col, priority
        for (int[] p : picks) {
            ParkingSpace s = lot.getSpace(p[0], p[1]);
            heap.insert(s, p[2]);
            steps.add(step("insert(" + s.getId() + ", priority " + p[2] + ")", "sifted up into place",
                    map("array", heap.snapshot(), "valid", heap.isValidHeap())));
        }
        steps.add(step("peekMin()", heap.peekMin().getId() + " has the lowest number (" + heap.peekMinPriority() + ")",
                map("array", heap.snapshot())));
        while (!heap.isEmpty()) {
            int pr = heap.peekMinPriority();
            ParkingSpace s = heap.extractMin();
            steps.add(step("extractMin()", s.getId() + " (priority " + pr + ")",
                    map("array", heap.snapshot(), "valid", heap.isValidHeap())));
        }
        return map("title", "Array-based min-heap", "mode", MODE,
                "indexRules", "parent = (i-1)/2, left child = 2i+1, right child = 2i+2",
                "complexity", "insert O(log N), extractMin O(log N), peekMin O(1), buildHeap O(N).",
                "note", "Extraction always returns priorities in ascending order: 1, 3, 4, 5, 7, 9.", "steps", steps);
    }

    // ---------------------------------------------------------------- allocation

    public Map<String, Object> allocationDemo() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (VehicleCategory cat : VehicleCategory.values()) {
            ParkingLot empty = new ParkingLot();
            rows.add(allocationRow(cat, "Empty lot", empty));

            ParkingLot designatedFull = new ParkingLot();
            int n = 0;
            if (cat.getDesignatedSpaceType() != null) {
                for (ParkingSpace s : designatedFull.allSpaces()) {
                    if (s.getType() == cat.getDesignatedSpaceType()) designatedFull.assign(s.getRow(), s.getCol(), car("X" + n++, VehicleCategory.STANDARD));
                }
                rows.add(allocationRow(cat, "All " + cat.getDesignatedSpaceType() + " spaces taken", designatedFull));
            }
        }
        ParkingLot standardFull = new ParkingLot();
        int n = 0;
        for (ParkingSpace s : standardFull.allSpaces()) {
            if (s.getType() == parksmart.model.SpaceType.STANDARD) standardFull.assign(s.getRow(), s.getCol(), car("S" + n++, VehicleCategory.STANDARD));
        }
        rows.add(allocationRow(VehicleCategory.STANDARD, "All STANDARD spaces taken (special spaces still free)", standardFull));
        rows.add(allocationRow(VehicleCategory.EV, "All STANDARD spaces taken (EV spaces still free)", standardFull));
        return map("title", "Allocation priorities and compatibility", "mode", MODE,
                "rules", Arrays.asList(
                        "STANDARD spaces can be used by every category (fallback for special categories).",
                        "ACCESSIBLE, EV_CHARGING and VIP spaces can only be used by the matching category.",
                        "Priority = distance score for the designated type; distance score + 1000 for fallback standard spaces.",
                        "The min-heap returns the lowest priority number among free compatible spaces."),
                "scenarios", rows,
                "complexity", "Whole allocation: scan 50 spaces O(N) + heapify O(N) + extract O(log N) = O(N).");
    }

    private Map<String, Object> allocationRow(VehicleCategory cat, String scenario, ParkingLot lot) {
        List<PriorityAllocationService.Candidate> top = allocation.rankCandidates(lot, cat, 3);
        List<String> ranked = new ArrayList<>();
        for (PriorityAllocationService.Candidate c : top) {
            ranked.add(c.spaceId() + " [" + c.type() + ", distance " + c.distanceScore() + ", priority " + c.priority() + "]");
        }
        return map("vehicleCategory", cat.name(), "scenario", scenario,
                "chosenSpace", top.isEmpty() ? "NONE (vehicle would wait in the queue)" : top.get(0).spaceId(),
                "topCandidates", ranked);
    }

    // ---------------------------------------------------------------- complexity

    public Map<String, Object> complexityTable() {
        List<Map<String, String>> rows = new ArrayList<>();
        rows.add(row("2D array access / assign / release", "O(1)", "Address computed from [row][col]."));
        rows.add(row("Linear search", "O(N)", "N = 50 spaces; worst case inspects all."));
        rows.add(row("Hash table put / get / remove", "O(1) average, O(n) worst", "Worst case: all keys collide in one bucket."));
        rows.add(row("Queue enqueue / dequeue / peek", "O(1)", "Circular array, front/rear indexes."));
        rows.add(row("Queue positionOf (duplicate / position check)", "O(n)", "Walks the queue."));
        rows.add(row("Min-heap insert / extractMin", "O(log N)", "Height of the tree is log2(N)."));
        rows.add(row("Min-heap buildHeap (heapify)", "O(N)", "Bottom-up sift down."));
        rows.add(row("One allocation (scan + heapify + extract)", "O(N)", "N = 50, so at most 50 spaces are examined."));
        rows.add(row("Admit from queue after a checkout", "O(Q x N)", "Q waiting vehicles, each needs one allocation."));
        rows.add(row("SQL queries", "Depends on indexes", "Filtered unique indexes make active-session checks index seeks; history uses TOP(n) ordered scans. Not part of the Java structures."));
        return map("title", "Complexity summary", "rows", rows);
    }

    private static Map<String, String> row(String op, String cx, String note) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("operation", op);
        m.put("complexity", cx);
        m.put("note", note);
        return m;
    }
}
