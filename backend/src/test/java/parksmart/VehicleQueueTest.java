package parksmart;

import static org.junit.jupiter.api.Assertions.*;

import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;
import parksmart.model.Vehicle;
import parksmart.model.VehicleCategory;
import parksmart.structures.VehicleQueue;

class VehicleQueueTest {
    private Vehicle car(String plate) { return new Vehicle(plate, VehicleCategory.STANDARD, null); }

    @Test
    void firstInFirstOut() {
        VehicleQueue q = new VehicleQueue(5);
        q.enqueue(car("A1"));
        q.enqueue(car("B2"));
        q.enqueue(car("C3"));
        assertEquals("A1", q.peek().getLicensePlate());
        assertEquals("A1", q.dequeue().getLicensePlate());
        assertEquals("B2", q.dequeue().getLicensePlate());
        assertEquals(1, q.size());
    }

    @Test
    void wrapsAroundCorrectly() {
        VehicleQueue q = new VehicleQueue(3);
        q.enqueue(car("A1")); q.enqueue(car("B2")); q.enqueue(car("C3"));
        assertEquals("A1", q.dequeue().getLicensePlate());
        q.enqueue(car("D4"));                      // D4 is written into slot 0 (wrapped); next free slot is 1
        assertEquals(1, q.getRear());
        assertEquals(1, q.getFront());
        assertTrue(q.isFull());
        assertEquals("B2", q.toArray()[0].getLicensePlate());
        assertEquals("D4", q.toArray()[2].getLicensePlate());
    }

    @Test
    void emptyAndFullAreHandled() {
        VehicleQueue q = new VehicleQueue(1);
        assertTrue(q.isEmpty());
        assertThrows(NoSuchElementException.class, q::dequeue);
        assertThrows(NoSuchElementException.class, q::peek);
        q.enqueue(car("A1"));
        assertThrows(IllegalStateException.class, () -> q.enqueue(car("B2")));
        assertEquals(1, q.size());
    }

    @Test
    void positionLookupIsOneBased() {
        VehicleQueue q = new VehicleQueue(4);
        q.enqueue(car("A1")); q.enqueue(car("B2"));
        assertEquals(1, q.positionOf("a1"));
        assertEquals(2, q.positionOf("B2"));
        assertEquals(-1, q.positionOf("Z9"));
    }
}
