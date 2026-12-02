package parksmart;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumMap;
import org.junit.jupiter.api.Test;
import parksmart.model.ParkingSpace;
import parksmart.model.SpaceType;
import parksmart.model.Vehicle;
import parksmart.model.VehicleCategory;
import parksmart.structures.ParkingLot;

class ParkingLotTest {
    private Vehicle car(String plate) { return new Vehicle(plate, VehicleCategory.STANDARD, null); }

    @Test
    void emptyLotHasExactly50SpacesWithDocumentedDistribution() {
        ParkingLot lot = new ParkingLot();
        assertEquals(50, lot.totalSpaces());
        assertEquals(50, lot.allSpaces().size());
        assertEquals(50, lot.countAvailable());
        EnumMap<SpaceType, Integer> counts = new EnumMap<>(SpaceType.class);
        for (ParkingSpace s : lot.allSpaces()) counts.merge(s.getType(), 1, Integer::sum);
        assertEquals(4, counts.get(SpaceType.ACCESSIBLE));
        assertEquals(4, counts.get(SpaceType.VIP));
        assertEquals(6, counts.get(SpaceType.EV_CHARGING));
        assertEquals(36, counts.get(SpaceType.STANDARD));
    }

    @Test
    void directAccessAndIds() {
        ParkingLot lot = new ParkingLot();
        assertEquals("R1C1", lot.getSpace(0, 0).getId());
        assertEquals("R5C10", lot.getSpace(4, 9).getId());
        assertSame(lot.getSpace(2, 3), lot.getSpaceById("r3c4"));
    }

    @Test
    void invalidIndicesAreRejected() {
        ParkingLot lot = new ParkingLot();
        assertThrows(IllegalArgumentException.class, () -> lot.getSpace(5, 0));
        assertThrows(IllegalArgumentException.class, () -> lot.getSpace(0, -1));
        assertThrows(IllegalArgumentException.class, () -> lot.getSpaceById("R6C1"));
        assertThrows(IllegalArgumentException.class, () -> lot.getSpaceById("hello"));
    }

    @Test
    void noSpaceCanHaveTwoActiveAssignments() {
        ParkingLot lot = new ParkingLot();
        lot.assign(1, 1, car("AAA-111"));
        assertThrows(IllegalStateException.class, () -> lot.assign(1, 1, car("BBB-222")));
        assertEquals(1, lot.countOccupied());
        lot.release(1, 1);
        assertEquals(0, lot.countOccupied());
        assertThrows(IllegalStateException.class, () -> lot.release(1, 1));
    }

    @Test
    void linearSearchCountsInspectedSpaces() {
        ParkingLot lot = new ParkingLot();
        lot.assign(0, 0, car("FIRST-1"));
        lot.assign(4, 9, car("LAST-3"));
        ParkingLot.SearchResult first = lot.linearSearch(" first-1 ");
        assertTrue(first.found());
        assertEquals(1, first.inspected());
        ParkingLot.SearchResult last = lot.linearSearch("LAST-3");
        assertTrue(last.found());
        assertEquals(50, last.inspected());
        ParkingLot.SearchResult missing = lot.linearSearch("NOPE");
        assertFalse(missing.found());
        assertNull(missing.space());
        assertEquals(50, missing.inspected());
    }
}
