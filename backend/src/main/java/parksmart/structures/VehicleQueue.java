package parksmart.structures;

import java.util.NoSuchElementException;
import parksmart.model.Vehicle;

/**
 * Hand-written FIFO queue backed by a circular array.
 * front = index of the oldest item, rear = index where the next item will be written.
 * Both indexes wrap around with the % operator, so no shifting of elements is ever needed.
 */
public class VehicleQueue {
    private final Vehicle[] items;
    private int front = 0;
    private int rear = 0;
    private int size = 0;

    public VehicleQueue(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("Queue capacity must be at least 1.");
        this.items = new Vehicle[capacity];
    }

    /** Adds to the back. O(1). */
    public void enqueue(Vehicle vehicle) {
        if (vehicle == null) throw new IllegalArgumentException("Cannot enqueue null.");
        if (isFull()) throw new IllegalStateException("Waiting queue is full (capacity " + items.length + ").");
        items[rear] = vehicle;
        rear = (rear + 1) % items.length;
        size++;
    }

    /** Removes and returns the front item. O(1). */
    public Vehicle dequeue() {
        if (isEmpty()) throw new NoSuchElementException("Queue is empty.");
        Vehicle v = items[front];
        items[front] = null;                 // let go of the reference
        front = (front + 1) % items.length;
        size--;
        return v;
    }

    /** Returns the front item without removing it. O(1). */
    public Vehicle peek() {
        if (isEmpty()) throw new NoSuchElementException("Queue is empty.");
        return items[front];
    }

    public boolean isEmpty() { return size == 0; }
    public boolean isFull() { return size == items.length; }
    public int size() { return size; }
    public int capacity() { return items.length; }
    public int getFront() { return front; }
    public int getRear() { return rear; }

    /** 1-based position of a plate (1 = next in line), or -1 if it is not queued. O(n). */
    public int positionOf(String licensePlate) {
        String wanted = Vehicle.normalizePlate(licensePlate);
        for (int i = 0; i < size; i++) {
            if (items[(front + i) % items.length].getLicensePlate().equals(wanted)) return i + 1;
        }
        return -1;
    }

    public boolean contains(String licensePlate) { return positionOf(licensePlate) != -1; }

    /** Copy of the contents in FIFO order (front first). */
    public Vehicle[] toArray() {
        Vehicle[] copy = new Vehicle[size];
        for (int i = 0; i < size; i++) copy[i] = items[(front + i) % items.length];
        return copy;
    }
}
