package parksmart.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import parksmart.model.ParkingSpace;
import parksmart.model.SpaceType;
import parksmart.model.Vehicle;
import parksmart.model.VehicleCategory;
import parksmart.structures.ParkingLot;
import parksmart.structures.ParkingMinHeap;

/**
 * Chooses a parking space for a vehicle using the custom min-heap.
 *
 * ELIGIBILITY (who may use which space):
 *   - STANDARD space : any vehicle may use it (this is the fallback for special categories).
 *   - ACCESSIBLE / EV_CHARGING / VIP space : ONLY a vehicle of the matching category.
 *
 * PRIORITY (lower = better):
 *   priority = distanceScore                    if the space is the vehicle's designated type
 *   priority = distanceScore + 1000             if it is only a fallback STANDARD space
 * The +1000 penalty makes every designated space beat every fallback space.
 * STANDARD vehicles have no designated type, so for them every eligible space is a plain STANDARD space.
 *
 * The heap is rebuilt from the live grid for every allocation, so it can never contain stale entries.
 * Cost: scan 50 spaces O(N) + bottom-up heapify O(N) + one extraction O(log N) = O(N) overall.
 */
public class PriorityAllocationService {
    public static final int FALLBACK_PENALTY = 1000;

    /** One ranked candidate, for explanations and demos. */
    public record Candidate(String spaceId, SpaceType type, int distanceScore, int priority, boolean designated) { }

    /** Can this vehicle category ever use this space type? (Ignores whether the space is free.) */
    public boolean isCompatible(VehicleCategory category, ParkingSpace space) {
        return space.getType() == SpaceType.STANDARD || space.getType() == category.getDesignatedSpaceType();
    }

    public int priorityFor(VehicleCategory category, ParkingSpace space) {
        boolean designated = space.getType() == category.getDesignatedSpaceType();
        return space.getPriorityScore() + (designated ? 0 : FALLBACK_PENALTY);
    }

    private ParkingMinHeap buildHeap(ParkingLot lot, VehicleCategory category) {
        List<ParkingSpace> candidates = new ArrayList<>();
        for (ParkingSpace s : lot.allSpaces()) {
            if (s.isAvailable() && isCompatible(category, s)) candidates.add(s);
        }
        ParkingMinHeap heap = new ParkingMinHeap(Math.max(1, candidates.size()));
        heap.buildHeap(candidates, s -> priorityFor(category, s));
        return heap;
    }

    /** The best free, compatible space, or empty if the vehicle must wait. Does NOT change the lot. */
    public Optional<ParkingSpace> selectSpace(ParkingLot lot, Vehicle vehicle) {
        ParkingMinHeap heap = buildHeap(lot, vehicle.getCategory());
        if (heap.isEmpty()) return Optional.empty();
        return Optional.of(heap.extractMin());
    }

    /** The best {@code limit} candidates in the order the heap would hand them out. */
    public List<Candidate> rankCandidates(ParkingLot lot, VehicleCategory category, int limit) {
        ParkingMinHeap heap = buildHeap(lot, category);
        List<Candidate> ranked = new ArrayList<>();
        while (!heap.isEmpty() && ranked.size() < limit) {
            int priority = heap.peekMinPriority();
            ParkingSpace s = heap.extractMin();
            ranked.add(new Candidate(s.getId(), s.getType(), s.getPriorityScore(), priority,
                    s.getType() == category.getDesignatedSpaceType()));
        }
        return ranked;
    }
}
