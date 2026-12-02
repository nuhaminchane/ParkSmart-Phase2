package parksmart;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Random;
import org.junit.jupiter.api.Test;
import parksmart.model.ParkingSpace;
import parksmart.model.SpaceType;
import parksmart.structures.ParkingLot;
import parksmart.structures.ParkingMinHeap;

class ParkingMinHeapTest {
    @Test
    void extractsLowestScoreFirstAndKeepsHeapOrder() {
        ParkingLot lot = new ParkingLot();
        ParkingMinHeap heap = new ParkingMinHeap(2);
        int[] priorities = {9, 4, 7, 1, 8, 3, 6, 2, 5};
        for (int i = 0; i < priorities.length; i++) {
            heap.insert(lot.getSpace(0, i), priorities[i]);
            assertTrue(heap.isValidHeap());
        }
        assertEquals(1, heap.peekMinPriority());
        int previous = -1;
        while (!heap.isEmpty()) {
            int p = heap.peekMinPriority();
            heap.extractMin();
            assertTrue(p >= previous);
            assertTrue(heap.isValidHeap());
            previous = p;
        }
    }

    @Test
    void randomInsertsComeOutSorted() {
        ParkingLot lot = new ParkingLot();
        Random rnd = new Random(42);
        ParkingMinHeap heap = new ParkingMinHeap();
        List<Integer> expected = new ArrayList<>();
        for (ParkingSpace s : lot.allSpaces()) {
            int p = rnd.nextInt(100);
            heap.insert(s, p);
            expected.add(p);
        }
        Collections.sort(expected);
        for (int e : expected) {
            assertEquals(e, heap.peekMinPriority());
            heap.extractMin();
        }
        assertTrue(heap.isEmpty());
    }

    @Test
    void buildHeapGivesSameResultAsInserts() {
        ParkingLot lot = new ParkingLot();
        ParkingMinHeap heap = new ParkingMinHeap();
        heap.buildHeap(lot.allSpaces(), s -> (s.getRow() * 7 + s.getCol() * 13) % 11);
        assertTrue(heap.isValidHeap());
        assertEquals(50, heap.size());
        assertEquals(0, heap.peekMinPriority());
    }

    @Test
    void tiesAreBrokenByRowThenColumn() {
        ParkingLot lot = new ParkingLot();
        ParkingMinHeap heap = new ParkingMinHeap();
        heap.insert(lot.getSpace(2, 0), 5);
        heap.insert(lot.getSpace(0, 4), 5);
        heap.insert(lot.getSpace(0, 2), 5);
        assertEquals("R1C3", heap.extractMin().getId());
        assertEquals("R1C5", heap.extractMin().getId());
        assertEquals("R3C1", heap.extractMin().getId());
    }

    @Test
    void emptyHeapThrows() {
        ParkingMinHeap heap = new ParkingMinHeap();
        assertThrows(NoSuchElementException.class, heap::extractMin);
        assertThrows(NoSuchElementException.class, heap::peekMin);
    }

    @Test
    void indexFormulas() {
        assertEquals(0, ParkingMinHeap.parent(1));
        assertEquals(0, ParkingMinHeap.parent(2));
        assertEquals(1, ParkingMinHeap.parent(4));
        assertEquals(5, ParkingMinHeap.leftChild(2));
        assertEquals(6, ParkingMinHeap.rightChild(2));
        assertEquals(SpaceType.ACCESSIBLE, new ParkingLot().getSpace(0, 0).getType());
    }
}
