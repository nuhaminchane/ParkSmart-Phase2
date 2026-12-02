# ParkSmart: Smart Parking Lot Management & Space Allocation System

A student project that shows data structures and algorithms (2D array, circular-array queue, hash table, linear search, min-heap) working inside a real web application.

**React website** (port 5173) → **Java Spring Boot REST API** (port 8080) → **Microsoft SQL Server**

```
 Browser                Java backend (Spring Boot)                     Database
┌────────────┐  JSON  ┌────────────────────────────────────┐  JDBC  ┌──────────────┐
│ React pages│ <────> │ Controllers → ParkingService       │ <────> │ SQL Server   │
│ (no logic) │  /api  │   ParkingLot[5][10]  VehicleQueue  │        │ 4 tables     │
└────────────┘        │   VehicleHashTable  ParkingMinHeap │        └──────────────┘
                      └────────────────────────────────────┘
```
The browser never talks to SQL Server. All allocation, billing and data-structure work is done in Java.

## 1. Verification status (read this first)

| Part | Status |
|---|---|
| Java core (data structures, allocation, billing, service logic, queue policy, recovery, DB-failure handling) | **Compiled with JDK 21 and 50 unit tests passed**, using a tiny stand-in for JUnit and an in-memory fake database |
| JDBC repository | Compiled against `java.sql`; **never run against a real SQL Server** |
| Spring Boot layer (controllers, config, `pom.xml`) | Type-checked against hand-made stubs only; **never started, Maven never run** |
| SQL scripts | **Not executed** (no SQL Server available when this was built) |
| React frontend | All 18 files syntax-checked; validation logic tested under plain Node; **`npm install`, `vite build` and the browser UI were never run** |

So the first run on your computer is the real test. Section 8 lists the likely problems and fixes. No `package-lock.json` is included (it can only be created by `npm install`; yours will appear after the first install).

## 2. Technologies and versions

| Tool | Version used | Notes |
|---|---|---|
| JDK | 21 (LTS) | `java -version` |
| Maven | 3.9+ | or use your IDE's Maven |
| Spring Boot | 3.5.6 | If Maven cannot find it, change `<version>` in `backend/pom.xml` to the latest 3.5.x |
| SQL Server JDBC driver | managed by Spring Boot | |
| Node.js | 22 LTS (20.19+ also works) | Required by Vite 7 |
| React / Vite | 19.1 / 7 | |
| SQL Server | 2019 or newer (Express is fine) + SSMS | |

## 3. Folder structure

```
ParkSmart_Project/
├── backend/            Java + Maven
│   ├── pom.xml
│   ├── config/database.properties.example
│   └── src/main/java/parksmart/
│       ├── model/        Vehicle, ParkingSpace, ParkingSession, enums
│       ├── structures/   ParkingLot (2D array + linear search), VehicleQueue, VehicleHashTable, ParkingMinHeap
│       ├── service/      ParkingService, BillingService, PriorityAllocationService, AlgorithmDemoService
│       ├── repository/   ParkingRepository (interface), JdbcParkingRepository
│       ├── controller/   Dashboard, Vehicle, Parking, Queue, Algorithm controllers
│       ├── dto/          Dtos (JSON response shapes)
│       ├── config/       DatabaseConfig (beans, startup recovery, CORS)
│       └── exception/    ApiException family, GlobalExceptionHandler
├── frontend/           React + Vite (src/components, src/hooks, src/utils, src/api.js)
├── database/           01_create_database.sql, 02_seed_parking_spaces.sql, 03_create_app_login.sql, 99_reset_demo_data.sql
└── docs/               architecture, algorithms, React guide, testing, presentation, teaching walkthrough
```
Changes from the suggested structure: added `dto/Dtos.java` (response shapes), `AlgorithmDemoService`, an extra `ApiException` family, and `ParkingRepository` is an interface (so tests can use an in-memory fake). `model/ParkingSession` is a Java record.

## 4. Database setup

1. Install SQL Server and SSMS. During setup choose **Mixed Mode** authentication (so SQL logins work) and set an `sa` password.
2. Open **SQL Server Configuration Manager → SQL Server Network Configuration → Protocols → TCP/IP → Enabled**, make sure port **1433** is used (IPAll → TCP Port 1433), then restart the SQL Server service. (For a named instance such as `SQLEXPRESS`, also start the *SQL Server Browser* service or set a fixed port.)
3. In SSMS run, in order: `database/01_create_database.sql`, then `database/02_seed_parking_spaces.sql`. Optionally `03_create_app_login.sql` (edit its password first) to avoid using `sa`.
4. Copy `backend/config/database.properties.example` to `backend/config/database.properties` and enter your user name and password. That file is git-ignored. (Alternative: set environment variables `PARKSMART_DB_URL`, `PARKSMART_DB_USER`, `PARKSMART_DB_PASSWORD`.)

## 5. Run the backend

```
cd backend
mvn spring-boot:run
```
Wait for "Started ParkSmartApplication". At startup the backend rebuilds the array, hash table and queue from the database ("Recovered N parked and M waiting vehicles" in the log). If SQL Server is down the backend still starts; API calls return a clear HTTP 503 and recovery is retried automatically on the next request.

Quick check: open http://localhost:8080/api/dashboard in a browser. You should see JSON with `"totalSpaces":50`.

## 6. Run the frontend

```
cd frontend
npm install
npm run dev
```
Open **http://localhost:5173**. Vite forwards `/api` calls to port 8080 (see `vite.config.js`); the backend also allows CORS from `http://localhost:5173`.

## 7. Run the tests

```
cd backend  && mvn test        # 50 JUnit 5 tests (no database needed: they use an in-memory fake)
cd frontend && npm test        # Vitest: validation helper tests
```
See `docs/TESTING.md` for the scenario table and the manual website checklist.

## 8. Troubleshooting

| Symptom | Fix |
|---|---|
| Website shows "Cannot reach the ParkSmart backend" | Start the backend; check http://localhost:8080/api/dashboard |
| HTTP 503 "database is unavailable" | SQL Server not running, TCP/IP disabled, wrong port, or wrong user/password in `config/database.properties` |
| Login failed for user | Mixed Mode authentication off, or the login was not created (`03_create_app_login.sql`) |
| `PKIX path building failed` / SSL error | The default URL has `trustServerCertificate=true`; keep it for local development |
| Port 8080 or 5173 in use | Change `server.port` in `application.properties`, and the proxy target in `vite.config.js` |
| Maven cannot resolve Spring Boot 3.5.6 | Use the newest 3.5.x version in `pom.xml` |
| `Unsupported class file major version` | Maven is running on an older JDK; set `JAVA_HOME` to JDK 21 |
| `npm install` errors about Node version | Install Node 22 LTS |
| Want an empty lot again | Stop the backend, run `database/99_reset_demo_data.sql`, start the backend |

## 9. REST API summary

| Method & path | Purpose | Success status |
|---|---|---|
| `GET /api/dashboard` | totals, revenue, counts | 200 |
| `GET /api/parking/grid` | all 50 spaces | 200 |
| `GET /api/parking/history?limit=50` | newest sessions | 200 |
| `POST /api/vehicles/entry` | register entry (parks or queues) | 201 parked / 202 waiting |
| `POST /api/vehicles/checkout` | checkout + receipt + queue admissions | 200 |
| `GET /api/vehicles/search?plate=` | FastSpot lookup (hash table) | 200 (`NOT_FOUND` is a status inside a 200 reply) |
| `GET /api/queue` | waiting queue, FIFO order | 200 |
| `GET /api/algorithms/search-compare?plate=` | linear search vs hash lookup on the live lot | 200 |
| `GET /api/algorithms/demo/{array,queue,hash,linear-search,heap,allocation}` | sandbox runs of the real classes | 200 |
| `GET /api/algorithms/complexity` | complexity table | 200 |

Errors: `{"timestamp":"...","status":409,"error":"CONFLICT","message":"Vehicle ABC-123 is already parked in space R3C1."}`. Codes: 400 validation, 404 not found, 409 conflict (duplicate plate, queue full, checking out a waiting vehicle), 503 database error, 500 unexpected.

**Entry example**
```
POST /api/vehicles/entry
{"licensePlate":"abc-123","category":"EV","eligibilityInfo":null}

201 {"status":"PARKED","message":"Vehicle parked in space R5C1.","licensePlate":"ABC-123","category":"EV",
     "spaceId":"R5C1","row":5,"column":1,"entryTime":"2026-10-29T10:15:30.123","queuePosition":null,
     "allocationNote":"Closest free EV_CHARGING space chosen by the min-heap."}
```
**Waiting example**: `202 {"status":"WAITING","queuePosition":1,"spaceId":null,...}`

**Checkout example**
```
POST /api/vehicles/checkout   {"licensePlate":"ABC-123"}
200 {"receipt":{"licensePlate":"ABC-123","spaceId":"R5C1","durationSeconds":5400,"durationText":"1 h 30 min 0 s",
                "hourlyRate":100,"billableHours":2,"totalFee":200, ...},
     "admittedFromQueue":[{"licensePlate":"LATE-1","spaceId":"R5C1", ...}],"warnings":[]}
```

## 10. Rules at a glance

* **Layout (5 × 10 = 50)**: ACCESSIBLE R1C1–R1C4 (4), VIP R1C5, R1C6, R2C1, R2C2 (4), EV_CHARGING R5C1–R5C6 (6), STANDARD the other 36. Entrance at R1C1; distance score = row + col − 1 (lower is better).
* **Eligibility**: a STANDARD space is usable by anyone (fallback). ACCESSIBLE, EV_CHARGING and VIP spaces are usable only by ACCESSIBLE, EV and VIP vehicles respectively. Standard vehicles never take reserved spaces. ACCESSIBLE vehicles need a permit number, VIP vehicles a membership code.
* **Preference**: designated spaces first (priority = distance), otherwise the closest standard space (priority = distance + 1000).
* **Fees**: 100 currency units per started hour (`parksmart.hourly-rate`), computed from exact elapsed seconds. Waiting time is never charged.
* **Queue**: FIFO; see `docs/DATA_STRUCTURES_AND_ALGORITHMS.md` for the skip policy.

More documents are in `docs/`.
