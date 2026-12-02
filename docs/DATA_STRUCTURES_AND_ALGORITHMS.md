# Data Structures and Algorithms

All five are written by hand in Java in `backend/src/main/java/parksmart/structures/`. `HashMap`, `PriorityQueue`, `LinkedList` and `ArrayDeque` are **not** used for these. Ordinary `ArrayList`s appear only for supporting work (lists of spaces for display or heap loading).

## A. Two-dimensional array: `ParkingLot`
`ParkingSpace[][] parkingGrid = new ParkingSpace[5][10]` is the real layout. `getSpace(r, c)` validates the indexes and returns `parkingGrid[r][c]`; `assign`, `release` (refuse double assignment or releasing an empty space), `countOccupied/countAvailable` (a counter kept up to date).
**Why O(1):** an array is one block of memory; the address of `[r][c]` is *start + (r × 10 + c) × slotSize*, computed by arithmetic, regardless of how big the lot is.
Example: `getSpace(2, 3)` is `R3C4`. IDs are 1-based labels (`R` + (row+1) + `C` + (col+1)).

## B. FIFO queue: `VehicleQueue` (circular array)
Fields: `items[]`, `front` (oldest), `rear` (next free slot), `size`. 
* `enqueue`: `items[rear] = v; rear = (rear+1) % capacity; size++` — O(1). Full → `IllegalStateException`.
* `dequeue`: take `items[front]`, `front = (front+1) % capacity; size--` — O(1). Empty → `NoSuchElementException`.
* `peek`, `isEmpty`, `size`: O(1). `positionOf(plate)`: O(n) walk (used for duplicate checks and queue position).

Example, capacity 3: enqueue A,B,C (front 0, rear 0 after wrap) → dequeue A (front 1) → enqueue D goes into slot 0 (rear 1). No elements ever shift: the `%` makes the array behave like a ring.

### Queue policy: "first eligible vehicle, FIFO preserved"
After every checkout (and as a safety net before each new arrival) `admitWaitingVehicles()` does **one pass** over the queue: dequeue the front vehicle; if a compatible free space exists (chosen by the heap), commit to the database and park it; otherwise `enqueue` it again at the rear. After a full pass every vehicle that was skipped is back in its original relative order.
* A vehicle is skipped only when it **cannot** use any free space (e.g., a VIP at the head while only an EV space is free). It never loses its position relative to other skipped vehicles.
* Earlier vehicles always get the first chance at a freed space. A later vehicle is admitted ahead of an earlier one only if the earlier one is incompatible with every free space.
* Deterministic: same state → same result. Policy is identical for direct entry and queue admission because both call `PriorityAllocationService.selectSpace`.
* Queue capacity is 200 (`parksmart.queue-capacity`); when full, new arrivals get HTTP 409.

## C. Hash table: `VehicleHashTable`
Maps normalized plate (`trim` + upper case) → parked `Vehicle`.
* **Hash function:** `h = 31*h + char` over every character, `& 0x7fffffff` (non-negative), `% bucketCount`.
* **Why collisions occur:** there are far more possible plates than buckets, so different plates can map to the same bucket (pigeonhole principle: 6 plates in 5 buckets must collide).
* **Collision handling: separate chaining.** Each bucket holds a linked chain of `Node(key, value, next)`; new nodes go at the head; lookups compare keys along the chain.
* **Resize:** when `size > 0.75 × buckets` the array doubles and every node is re-placed (hash results depend on the array length).
* Operations: `put`, `get`, `remove`, `containsKey`, plus `lookup` (also reports bucket index and key comparisons).
* **Complexity:** average O(1) when the chains stay short (load factor ≤ 0.75 and a reasonable hash); worst case O(n) if all keys land in one bucket. The unit test with one bucket demonstrates that worst case.
* Entries are removed at checkout; history stays in the database. A waiting vehicle is *not* in the table, so it can never be reported as parked.

## D. Linear search: `ParkingLot.linearSearch(plate)`
Normalizes the plate and scans the grid row by row, counting `inspected` spaces, returning `SearchResult(found, space, inspected)`. Worst case (last space, or not parked) inspects all N = 50 → **O(N)**. It is separate from the hash lookup: `GET /api/algorithms/search-compare` runs both on the live lot, and the FastSpot page's "Demonstrate linear search" button shows the inspection count next to the hash result. A vehicle at `R3C1` needs 21 inspections but just 1 hash comparison.

## E. Min-heap: `ParkingMinHeap`
Array of `Entry(space, priority)`. Lower number = better; ties broken by row then column (deterministic).
* Indexes for node *i*: parent `(i-1)/2`, left `2i+1`, right `2i+2`.
* `insert`: put at the first free slot, then `siftUp` (swap with parent while smaller) — O(log N).
* `extractMin`: take the root, move the last element to the root, `siftDown` (swap with the smaller child while larger than it) — O(log N).
* `peekMin` O(1). `buildHeap` (Floyd heapify: sift down every non-leaf from the last to the root) O(N).

### How it allocates (`PriorityAllocationService`)
1. Scan all 50 spaces; keep those that are **free and compatible** with the vehicle's category (STANDARD spaces for everyone; ACCESSIBLE/EV_CHARGING/VIP spaces only for the matching category).
2. Priority = distance score for the vehicle's *designated* type; distance + 1000 for fallback standard spaces. So all designated spaces beat all fallback spaces.
3. `buildHeap` the candidates, `extractMin` → chosen space (or empty → vehicle waits).
The heap is rebuilt from the live grid for every allocation, so it can never contain a stale or occupied space.
**Honest cost:** scan O(N) + heapify O(N) + extract O(log N) = **O(N) per allocation**, with N = 50. The O(log N) figures describe single heap operations only.

## Complexity table

| Operation | Complexity |
|---|---|
| 2D array access / assign / release | O(1) |
| Linear search | O(N), N = 50 |
| Hash table put/get/remove | O(1) average, O(n) worst |
| Queue enqueue/dequeue/peek | O(1) |
| Queue positionOf | O(n) |
| Heap insert / extractMin | O(log N) |
| Heap buildHeap | O(N) |
| One full allocation (scan + heapify + extract) | O(N) |
| Admit from queue after checkout | O(Q × N), Q waiting vehicles |
| SQL queries | Separate from the above; active-session lookups use the filtered unique indexes, history uses `TOP(n)` ordered reads |

## Billing
`hours = ceil(seconds / 3600)` for any positive duration (integer ceiling `(s + 3599) / 3600`), `fee = hours × rate`. 20 min → 100, 60 min → 100, 90 min → 200, 125 min → 300. A zero-second stay costs 0. Duration comes from exact `LocalDateTime` values, never from display text; waiting time is excluded because `EntryTime` is set only when the vehicle parks.
