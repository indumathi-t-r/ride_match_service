# Real-Time Ride Matching Service

A concurrent backend platform built with **Java 17 + Spring Boot 3** that matches riders with nearby drivers in real time using WebSockets, with sub-100 ms match decision latency.

---

## Architecture Overview

```
Client (Rider / Driver)
    │
    ├── WebSocket (STOMP)   →  RideWebSocketController
    └── REST (HTTP)         →  RideController / DriverController
                                        │
                                MatchingService
                                        │
                              ┌─────────┴─────────┐
                        MatchingEngine        TripService
                        (in-memory,            (JPA + MySQL)
                         lock-free CAS)
                              │
                        DriverStateManager
                        (ConcurrentHashMap
                         + AtomicBoolean CAS)
```

**Key concurrency guarantees:**
- `DriverStateManager` uses a `ConcurrentHashMap` — no global lock for reads or writes.
- Each driver has an `AtomicBoolean` availability flag. Claiming a driver is a single `compareAndSet(true, false)` — impossible to double-assign.
- The matching scan is O(N) pure math — no DB hit in the hot path.
- DB writes happen after the CAS claim, keeping match latency in-memory.

---

## Prerequisites

| Tool | Version |
|------|---------|
| Java | 17+ |
| Maven | 3.9+ |
| MySQL | 8.0+ |
| VS Code | Latest |

---

## Setup

### 1. Install VS Code extensions

Open VS Code, press `Ctrl+Shift+P` → **"Extensions: Show Recommended Extensions"** → install all.

Or from the terminal:
```bash
code --install-extension vscjava.vscode-java-pack
code --install-extension vscjava.vscode-spring-boot-dashboard
code --install-extension vmware.vscode-spring-boot
```

### 2. Set up MySQL

```sql
-- Run in MySQL client
CREATE DATABASE IF NOT EXISTS ridematch
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'ridematch_user'@'localhost' IDENTIFIED BY 'password';
GRANT ALL PRIVILEGES ON ridematch.* TO 'ridematch_user'@'localhost';
FLUSH PRIVILEGES;
```

Then update `src/main/resources/application.yml`:
```yaml
spring:
  datasource:
    username: ridematch_user   # or root
    password: your_password
```

### 3. Clone / open the workspace

```bash
cd ~/ride-match
code .
```

---

## Build & Run

### Option A — Maven command line

```bash
# Clean build
mvn clean package -DskipTests

# Run (tables auto-created, seed data loaded)
mvn spring-boot:run

# Run with debug port 5005
mvn spring-boot:run -Dspring-boot.run.jvmArguments="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005"
```

### Option B — VS Code Spring Boot Dashboard

1. Open the **Spring Boot Dashboard** panel (left sidebar).
2. Click the ▶ button next to `ridematch`.

### Option C — VS Code Run & Debug

Press `F5` → select **"RideMatch - Run (dev)"**.

---

## Run Tests

```bash
# All tests (uses H2 in-memory — no MySQL needed)
mvn test

# Specific test class
mvn test -Dtest=MatchingEngineTest

# With coverage report
mvn verify
```

---

## API Reference

### REST Endpoints

#### Request a Ride
```http
POST /api/v1/rides/request
Content-Type: application/json

{
  "riderId": 1,
  "pickupLat": 37.7749,
  "pickupLng": -122.4194,
  "dropoffLat": 37.8044,
  "dropoffLng": -122.2712
}
```

#### Update Driver Location
```http
PUT /api/v1/drivers/1/location
Content-Type: application/json

{
  "driverId": 1,
  "latitude": 37.7780,
  "longitude": -122.4194,
  "available": true
}
```

#### List Available Drivers
```http
GET /api/v1/drivers?status=AVAILABLE
```

#### Get Trip Details
```http
GET /api/v1/rides/trips/{tripId}
```

#### Complete a Trip
```http
POST /api/v1/rides/trips/{tripId}/complete
```

#### Cancel a Trip
```http
POST /api/v1/rides/trips/{tripId}/cancel
```

#### Get Rider's Trip History
```http
GET /api/v1/rides/riders/{riderId}/trips
```

---

## WebSocket Flow

### Connect and subscribe (JavaScript / browser console)

```javascript
// 1. Load SockJS + STOMP from CDN or npm
const socket = new SockJS('http://localhost:8080/ws');
const client = Stomp.over(socket);

client.connect({}, function(frame) {
    console.log('Connected:', frame);

    // 2. Subscribe to match results for rider ID 1
    client.subscribe('/topic/ride/match/1', function(message) {
        const result = JSON.parse(message.body);
        console.log('Match result:', result);
    });

    // 3. Send a ride request
    client.send('/app/ride/request', {}, JSON.stringify({
        riderId: 1,
        pickupLat: 37.7749,
        pickupLng: -122.4194,
        dropoffLat: 37.8044,
        dropoffLng: -122.2712
    }));

    // 4. Driver sends location update
    client.send('/app/driver/location', {}, JSON.stringify({
        driverId: 1,
        latitude: 37.7780,
        longitude: -122.4194,
        available: true
    }));
});
```

### Test with Postman

1. Open Postman → **New** → **WebSocket Request**
2. URL: `ws://localhost:8080/ws/websocket`
3. Add header: `Upgrade: websocket`
4. Connect, then send raw STOMP frames:

```
CONNECT
accept-version:1.2
heart-beat:10000,10000

^@
```

```
SUBSCRIBE
id:sub-1
destination:/topic/ride/match/1

^@
```

```
SEND
destination:/app/ride/request
content-type:application/json

{"riderId":1,"pickupLat":37.7749,"pickupLng":-122.4194}
^@
```

*(`^@` = null byte, ASCII 0 — required STOMP frame terminator)*

---

## Seed Data

On startup, `data.sql` inserts:

| Entity | Records |
|--------|---------|
| Riders | 5 (Alice, Bob, Carol, David, Eva) |
| Drivers | 6 (5 AVAILABLE, 1 OFFLINE) — all near SF downtown |

Rider IDs: 1–5  
Driver IDs: 1–6 (check `/api/v1/drivers` to confirm)

---

## Sample curl Commands

```bash
# Quick smoke test — request a ride for rider 1
curl -X POST http://localhost:8080/api/v1/rides/request \
  -H "Content-Type: application/json" \
  -d '{"riderId":1,"pickupLat":37.7749,"pickupLng":-122.4194}'

# Update driver 1 location
curl -X PUT http://localhost:8080/api/v1/drivers/1/location \
  -H "Content-Type: application/json" \
  -d '{"driverId":1,"latitude":37.778,"longitude":-122.415,"available":true}'

# List all drivers
curl http://localhost:8080/api/v1/drivers

# Get trip history for rider 1
curl http://localhost:8080/api/v1/rides/riders/1/trips
```

---

## Project Structure

```
src/main/java/com/example/ridematch/
├── RideMatchApplication.java         Entry point
├── config/
│   ├── WebSocketConfig.java          STOMP broker setup
│   └── AppConfig.java                Async thread pool
├── controller/
│   ├── RideController.java           REST: ride requests & trips
│   └── DriverController.java         REST: driver management
├── dto/                              Request / response bodies
├── entity/                           JPA entities (Driver, Rider, Trip)
│   └── enums/                        DriverStatus, TripStatus
├── engine/
│   └── MatchingEngine.java           Haversine + CAS matching algorithm
├── exception/                        Custom exceptions + global handler
├── repository/                       Spring Data JPA interfaces
├── service/
│   ├── MatchingService.java          Orchestrates match flow
│   ├── DriverService.java            Driver CRUD + location updates
│   ├── RiderService.java             Rider CRUD
│   └── TripService.java              Trip lifecycle management
├── state/
│   ├── DriverLocationState.java      Per-driver atomic state
│   └── DriverStateManager.java       ConcurrentHashMap registry
└── websocket/
    └── RideWebSocketController.java  STOMP @MessageMapping handlers
```

---

## Optional Next Improvements

### Redis (distributed cache)
Replace `DriverStateManager` with a Redis Geo index for multi-instance deployments:
```
GEOADD drivers:available <lng> <lat> <driverId>
GEORADIUS drivers:available <lng> <lat> 5 km ASC COUNT 10
```

### Kafka (event streaming)
- Publish `RideRequested` and `DriverMatched` events to Kafka topics.
- Decouples the matching service from the notification service.
- Enables replay, analytics, and audit trails.

### Docker Compose
```yaml
services:
  mysql:
    image: mysql:8.0
    environment: { MYSQL_DATABASE: ridematch, MYSQL_ROOT_PASSWORD: password }
  ridematch:
    build: .
    ports: ["8080:8080"]
    depends_on: [mysql]
```

### Load Testing with k6
```javascript
// k6 script — 100 concurrent ride requests
import http from 'k6/http';
export default function () {
  http.post('http://localhost:8080/api/v1/rides/request',
    JSON.stringify({ riderId: Math.ceil(Math.random()*5),
                     pickupLat: 37.7749, pickupLng: -122.4194 }),
    { headers: { 'Content-Type': 'application/json' } });
}
// k6 run --vus 100 --duration 30s script.js
```

### JWT Authentication
Add `spring-boot-starter-security` and protect endpoints:
```
POST /api/v1/auth/login  →  returns JWT
All other endpoints require: Authorization: Bearer <token>
```

### Spring Actuator + Micrometer
```yaml
management:
  endpoints.web.exposure.include: health,metrics,prometheus
  metrics.export.prometheus.enabled: true
```
Then scrape with Prometheus + visualise in Grafana.
