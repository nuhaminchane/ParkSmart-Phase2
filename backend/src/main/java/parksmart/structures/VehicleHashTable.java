package parksmart.structures;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import parksmart.model.Vehicle;

/**
 * Hand-written hash table: normalized license plate -> active Vehicle.
 * Collisions are handled by SEPARATE CHAINING: every bucket holds a linked chain of nodes.
 * The table doubles its bucket array when the load factor (size / buckets) exceeds 0.75.
 */
public class VehicleHashTable {
    private static final double MAX_LOAD_FACTOR = 0.75;

    private static final class Node {
        final String key;
        Vehicle value;
        Node next;
        Node(String key, Vehicle value, Node next) { this.key = key; this.value = value; this.next = next; }
    }

    /** Lookup result that also reports which bucket was used and how many keys were compared. */
    public record LookupStats(Vehicle value, int bucketIndex, int comparisons) {
        public boolean found() { return value != null; }
    }

    private Node[] buckets;
    private int size = 0;
    private final boolean autoResize;

    public VehicleHashTable() { this(16, true); }

    /** autoResize=false is used by the demo so that collisions are guaranteed to be visible. */
    public VehicleHashTable(int capacity, boolean autoResize) {
        if (capacity < 1) throw new IllegalArgumentException("Capacity must be at least 1.");
        this.buckets = new Node[capacity];
        this.autoResize = autoResize;
    }

    /** Same rule as Vehicle.normalizePlate: trim + upper case. */
    public static String normalize(String key) {
        return key == null ? "" : key.trim().toUpperCase(Locale.ROOT);
    }

    /** Hash function: polynomial rolling hash (h = 31*h + char), made non-negative, then reduced to a bucket. */
    private static int hash(String key, int bucketCount) {
        int h = 0;
        for (int i = 0; i < key.length(); i++) {
            h = 31 * h + key.charAt(i);
        }
        return (h & 0x7fffffff) % bucketCount;
    }

    public int bucketIndexOf(String key) { return hash(normalize(key), buckets.length); }

    /** Inserts or replaces. Returns the previous value or null. Average O(1). */
    public Vehicle put(String key, Vehicle value) {
        String k = normalize(key);
        if (k.isEmpty()) throw new IllegalArgumentException("Key must not be blank.");
        int idx = hash(k, buckets.length);
        for (Node n = buckets[idx]; n != null; n = n.next) {
            if (n.key.equals(k)) {
                Vehicle old = n.value;
                n.value = value;
                return old;
            }
        }
        buckets[idx] = new Node(k, value, buckets[idx]);   // insert at the head of the chain
        size++;
        if (autoResize && size > buckets.length * MAX_LOAD_FACTOR) resize();
        return null;
    }

    /** Finds the vehicle and reports how much work it took. */
    public LookupStats lookup(String key) {
        String k = normalize(key);
        int idx = hash(k, buckets.length);
        int comparisons = 0;
        for (Node n = buckets[idx]; n != null; n = n.next) {
            comparisons++;
            if (n.key.equals(k)) return new LookupStats(n.value, idx, comparisons);
        }
        return new LookupStats(null, idx, comparisons);
    }

    public Vehicle get(String key) { return lookup(key).value(); }

    public boolean containsKey(String key) { return lookup(key).found(); }

    /** Removes the key. Returns the removed vehicle or null. Average O(1). */
    public Vehicle remove(String key) {
        String k = normalize(key);
        int idx = hash(k, buckets.length);
        Node prev = null;
        for (Node n = buckets[idx]; n != null; prev = n, n = n.next) {
            if (n.key.equals(k)) {
                if (prev == null) buckets[idx] = n.next; else prev.next = n.next;
                size--;
                return n.value;
            }
        }
        return null;
    }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    public int capacity() { return buckets.length; }

    /** Number of keys that share a bucket with an earlier key. */
    public int collisionCount() {
        int collisions = 0;
        for (Node head : buckets) {
            int len = 0;
            for (Node n = head; n != null; n = n.next) len++;
            if (len > 1) collisions += len - 1;
        }
        return collisions;
    }

    public int longestChain() {
        int longest = 0;
        for (Node head : buckets) {
            int len = 0;
            for (Node n = head; n != null; n = n.next) len++;
            longest = Math.max(longest, len);
        }
        return longest;
    }

    /** Keys per bucket, for demonstration screens. */
    public List<List<String>> bucketContents() {
        List<List<String>> result = new ArrayList<>();
        for (Node head : buckets) {
            List<String> chain = new ArrayList<>();
            for (Node n = head; n != null; n = n.next) chain.add(n.key);
            result.add(chain);
        }
        return result;
    }

    public List<Vehicle> values() {
        List<Vehicle> all = new ArrayList<>(size);
        for (Node head : buckets) {
            for (Node n = head; n != null; n = n.next) all.add(n.value);
        }
        return all;
    }

    /** Doubles the bucket array and re-places every node (hash results depend on the array length). */
    private void resize() {
        Node[] old = buckets;
        buckets = new Node[old.length * 2];
        for (Node head : old) {
            Node n = head;
            while (n != null) {
                Node next = n.next;
                int idx = hash(n.key, buckets.length);
                n.next = buckets[idx];
                buckets[idx] = n;
                n = next;
            }
        }
    }
}
