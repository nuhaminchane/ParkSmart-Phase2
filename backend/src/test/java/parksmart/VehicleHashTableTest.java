package parksmart;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import parksmart.model.Vehicle;
import parksmart.model.VehicleCategory;
import parksmart.structures.VehicleHashTable;

class VehicleHashTableTest {
    private Vehicle car(String plate) { return new Vehicle(plate, VehicleCategory.STANDARD, null); }

    @Test
    void putGetRemoveContains() {
        VehicleHashTable t = new VehicleHashTable();
        Vehicle v = car("abc-123");
        assertNull(t.put("abc-123", v));
        assertTrue(t.containsKey("ABC-123"));
        assertSame(v, t.get("  Abc-123 "));       // normalization: trim + upper case
        assertSame(v, t.remove("ABC-123"));
        assertFalse(t.containsKey("ABC-123"));
        assertNull(t.get("ABC-123"));
        assertEquals(0, t.size());
    }

    @Test
    void collisionsAreHandledByChaining() {
        VehicleHashTable t = new VehicleHashTable(1, false);   // a single bucket: everything collides
        for (int i = 0; i < 6; i++) t.put("PLATE-" + i, car("PLATE-" + i));
        assertEquals(6, t.size());
        assertEquals(5, t.collisionCount());
        assertEquals(6, t.longestChain());
        for (int i = 0; i < 6; i++) assertNotNull(t.get("PLATE-" + i));
        t.remove("PLATE-3");                                    // remove from the middle of a chain
        assertNull(t.get("PLATE-3"));
        assertNotNull(t.get("PLATE-2"));
        assertNotNull(t.get("PLATE-4"));
        assertEquals(5, t.size());
        assertEquals(5, t.lookup("MISSING-KEY").comparisons());   // a miss walks the whole chain
    }

    @Test
    void resizeKeepsEveryEntry() {
        VehicleHashTable t = new VehicleHashTable(2, true);
        for (int i = 0; i < 200; i++) t.put("CAR-" + i, car("CAR-" + i));
        assertTrue(t.capacity() > 2);
        assertEquals(200, t.size());
        for (int i = 0; i < 200; i++) assertNotNull(t.get("CAR-" + i));
    }

    @Test
    void putReplacesExistingKeyWithoutGrowing() {
        VehicleHashTable t = new VehicleHashTable();
        Vehicle first = car("X-1");
        Vehicle second = car("X-1");
        t.put("X-1", first);
        assertSame(first, t.put("x-1", second));
        assertEquals(1, t.size());
        assertSame(second, t.get("X-1"));
    }

    @Test
    void blankKeyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new VehicleHashTable().put("   ", car("A")));
    }
}
