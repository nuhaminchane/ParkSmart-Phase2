package parksmart.structures;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.function.ToIntFunction;
import parksmart.model.ParkingSpace;

/**
 * Hand-written binary MIN-heap stored in a plain array (no java.util.PriorityQueue).
 * A LOWER priority number means a BETTER space, so the best space is always at index 0.
 *
 * Index rules for a node at index i:  parent = (i-1)/2,  left child = 2i+1,  right child = 2i+2.
 * Ties on priority are broken by row, then column, so the result is deterministic.
 */
public class ParkingMinHeap {

    /** A space together with the priority it was inserted with. */
    public static final class Entry {
        private final ParkingSpace space;
        private final int priority;
        Entry(ParkingSpace space, int priority) { this.space = space; this.priority = priority; }
        public ParkingSpace getSpace() { return space; }
        public int getPriority() { return priority; }
    }

    private Entry[] heap;
    private int size = 0;

    public ParkingMinHeap() { this(16); }

    public ParkingMinHeap(int initialCapacity) {
        heap = new Entry[Math.max(1, initialCapacity)];
    }

    public static int parent(int i) { return (i - 1) / 2; }
    public static int leftChild(int i) { return 2 * i + 1; }
    public static int rightChild(int i) { return 2 * i + 2; }

    /** Inserts using the space's own distance score as priority. O(log N). */
    public void insert(ParkingSpace space) {
        insert(space, space.getPriorityScore());
    }

    /** Inserts with an explicit priority (used for the designated-vs-fallback preference). O(log N). */
    public void insert(ParkingSpace space, int priority) {
        if (space == null) throw new IllegalArgumentException("Space must not be null.");
        if (size == heap.length) heap = Arrays.copyOf(heap, heap.length * 2);
        heap[size] = new Entry(space, priority);   // 1) put at the first free slot (bottom of the tree)
        size++;
        siftUp(size - 1);                           // 2) repair upwards
    }

    /** Removes and returns the best (lowest-priority-number) space. O(log N). */
    public ParkingSpace extractMin() {
        if (isEmpty()) throw new NoSuchElementException("Heap is empty.");
        Entry min = heap[0];
        heap[0] = heap[size - 1];   // move the last element to the root
        heap[size - 1] = null;
        size--;
        if (size > 0) siftDown(0);  // repair downwards
        return min.space;
    }

    /** Returns the best space without removing it. O(1). */
    public ParkingSpace peekMin() {
        if (isEmpty()) throw new NoSuchElementException("Heap is empty.");
        return heap[0].space;
    }

    public int peekMinPriority() {
        if (isEmpty()) throw new NoSuchElementException("Heap is empty.");
        return heap[0].priority;
    }

    public boolean isEmpty() { return size == 0; }
    public int size() { return size; }

    public void clear() {
        Arrays.fill(heap, 0, size, null);
        size = 0;
    }

    /** Moves the element at index i up while it is better than its parent. */
    public void siftUp(int i) {
        while (i > 0 && less(heap[i], heap[parent(i)])) {
            swap(i, parent(i));
            i = parent(i);
        }
    }

    /** Moves the element at index i down while a child is better than it. */
    public void siftDown(int i) {
        while (true) {
            int smallest = i;
            int left = leftChild(i);
            int right = rightChild(i);
            if (left < size && less(heap[left], heap[smallest])) smallest = left;
            if (right < size && less(heap[right], heap[smallest])) smallest = right;
            if (smallest == i) return;
            swap(i, smallest);
            i = smallest;
        }
    }

    /**
     * Builds the heap from a whole collection in O(N) (Floyd's bottom-up heapify):
     * copy everything into the array, then sift down every non-leaf node from the last one to the root.
     */
    public void buildHeap(Collection<ParkingSpace> spaces, ToIntFunction<ParkingSpace> priorityFunction) {
        clear();
        if (spaces.size() > heap.length) heap = new Entry[spaces.size()];
        for (ParkingSpace s : spaces) {
            heap[size++] = new Entry(s, priorityFunction.applyAsInt(s));
        }
        for (int i = size / 2 - 1; i >= 0; i--) siftDown(i);
    }

    /** Snapshot of the array for demo screens, e.g. "R1C1(1)". */
    public List<String> snapshot() {
        List<String> list = new ArrayList<>();
        for (int i = 0; i < size; i++) list.add(heap[i].space.getId() + "(" + heap[i].priority + ")");
        return list;
    }

    /** Checks the heap property for every parent/child pair (used by tests). */
    public boolean isValidHeap() {
        for (int i = 1; i < size; i++) {
            if (less(heap[i], heap[parent(i)])) return false;
        }
        return true;
    }

    private boolean less(Entry a, Entry b) {
        if (a.priority != b.priority) return a.priority < b.priority;
        if (a.space.getRow() != b.space.getRow()) return a.space.getRow() < b.space.getRow();
        return a.space.getCol() < b.space.getCol();
    }

    private void swap(int i, int j) {
        Entry tmp = heap[i];
        heap[i] = heap[j];
        heap[j] = tmp;
    }
}
