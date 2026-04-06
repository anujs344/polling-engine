# Real-Time Collaborative Polling Engine

A backend for a real-time collaborative polling platform where participants vote on polls and see results update live. Built with **Java 17**, **Spring Boot 3.2**, **MySQL**, **Redis**, and **WebSocket**.

## Table of Contents

- [Quick Start](#quick-start)
- [Architecture Overview](#architecture-overview)
- [Database Schema](#database-schema)
- [API Endpoints](#api-endpoints)
- [Concurrency Strategy](#concurrency-strategy)
- [Caching Strategy](#caching-strategy)
- [Real-Time Delivery (WebSocket)](#real-time-delivery-websocket)
- [Rate Limiting](#rate-limiting)
- [Running Tests](#running-tests)
- [Load Testing](#load-testing)
- [Scaling to 10K Concurrent Viewers](#scaling-to-10k-concurrent-viewers)
- [Assumptions & Trade-offs](#assumptions--trade-offs)

---

## Quick Start

### Using Docker Compose (Recommended)

```bash
docker-compose up --build
```

This starts:
- **App** on `http://localhost:8080`
- **MySQL** on port `3306`
- **Redis** on port `6379`

Flyway migrations run automatically on startup, seeding the 4 required polls.

### Manual Setup

Prerequisites: Java 17+, Maven, MySQL, Redis

```bash
# Create the database
mysql -u root -e "CREATE DATABASE IF NOT EXISTS polling_engine;"

# Start Redis
redis-server

# Build and run
mvn clean package -DskipTests
java -jar target/polling-engine-1.0.0.jar
```

---

## Architecture Overview

```
┌─────────────┐     ┌─────────────────────┐     ┌────────────┐
│   Clients   │────▶│   Spring Boot App   │────▶│   MySQL    │
│ (REST/WS)   │◀────│                     │     │            │
└─────────────┘     │  ┌───────────────┐  │     └────────────┘
                    │  │ Vote Service  │  │
                    │  │ (Atomic Ops)  │  │     ┌────────────┐
                    │  └───────────────┘  │────▶│   Redis    │
                    │  ┌───────────────┐  │     │  (Cache)   │
                    │  │ WebSocket     │  │     └────────────┘
                    │  │ Broadcaster   │  │
                    │  └───────────────┘  │
                    └─────────────────────┘
```

---

## Database Schema

### Tables

**`polls`** - Stores poll metadata
| Column     | Type                     | Description               |
|------------|--------------------------|---------------------------|
| id         | VARCHAR(50) PK           | Unique poll identifier    |
| code       | VARCHAR(20) UNIQUE       | Shareable poll code       |
| question   | TEXT                     | Poll question             |
| status     | VARCHAR(10)              | OPEN or CLOSED            |
| expires_at | DATETIME(6)              | Optional expiration time  |
| created_at | DATETIME(6)              | Creation timestamp        |

**`poll_options`** - Stores options with denormalized vote counts
| Column     | Type         | Description                              |
|------------|--------------|------------------------------------------|
| id         | VARCHAR(50) PK | Unique option identifier               |
| poll_id    | VARCHAR(50) FK | Reference to polls table               |
| text       | TEXT         | Option display text                      |
| vote_count | INTEGER      | Denormalized count (CHECK >= 0)          |

**`votes`** - Stores individual votes (one per user per poll)
| Column     | Type                     | Description              |
|------------|--------------------------|--------------------------|
| id         | BIGINT AUTO_INCREMENT PK | Auto-increment ID        |
| poll_id    | VARCHAR(50) FK           | Reference to polls       |
| user_id    | VARCHAR(100)             | Voter identifier         |
| option_id  | VARCHAR(50) FK           | Selected option          |
| created_at | DATETIME(6)              | First vote timestamp     |
| updated_at | DATETIME(6)              | Last modification time   |

**UNIQUE constraint**: `(poll_id, user_id)` ensures one vote per user per poll.

### Index Justifications

| Index                          | Purpose                                                  |
|--------------------------------|----------------------------------------------------------|
| `idx_polls_code`               | Fast O(1) lookup by shareable code (primary access path) |
| `idx_polls_status`             | Efficient filtering for listing open polls               |
| `idx_poll_options_poll_id`     | Fast retrieval of all options for a given poll            |
| `idx_votes_option_id`          | Supports count aggregation verification per option       |
| `idx_votes_poll_id`            | Supports counting total votes for a poll                 |
| `uq_votes_poll_user` (unique)  | Enforces one-vote-per-user and enables fast vote lookup   |

### Design Decision: Denormalized `vote_count`

The `vote_count` column on `poll_options` is denormalized. This avoids `COUNT(*)` aggregation queries on every results fetch (which would be O(n) on the votes table). Instead, counts are maintained atomically via `UPDATE ... SET vote_count = vote_count + 1`. The `CHECK (vote_count >= 0)` constraint acts as a safety net against bugs.

---

## API Endpoints

### Poll Lookup

```
GET /api/polls/{code}              → Get poll details by shareable code
GET /api/polls?status=open&page=0&size=10  → List open polls (paginated)
```

### Voting (Participant)

```
POST   /api/polls/{code}/vote      → Cast or change a vote
DELETE /api/polls/{code}/vote      → Retract a vote (X-User-Id header)
GET    /api/polls/{code}/vote      → Get current user's vote (X-User-Id header)
```

### Live Results

```
GET /api/polls/{code}/results      → Current results snapshot
WS  ws://localhost:8080/ws/polls/{code}/results  → Real-time results stream
```

### Sample Requests

**Cast a vote:**
```bash
curl -X POST http://localhost:8080/api/polls/FT2024/vote \
  -H "Content-Type: application/json" \
  -d '{"userId": "user_abc123", "optionId": "opt_001b"}'
```

**Switch a vote (same endpoint, idempotent):**
```bash
curl -X POST http://localhost:8080/api/polls/FT2024/vote \
  -H "Content-Type: application/json" \
  -d '{"userId": "user_abc123", "optionId": "opt_001c"}'
```

**Retract a vote:**
```bash
curl -X DELETE http://localhost:8080/api/polls/FT2024/vote \
  -H "X-User-Id: user_abc123"
```

**Get current vote:**
```bash
curl http://localhost:8080/api/polls/FT2024/vote \
  -H "X-User-Id: user_abc123"
```

**Get results:**
```bash
curl http://localhost:8080/api/polls/FT2024/results
```

**Get poll details:**
```bash
curl http://localhost:8080/api/polls/FT2024
```

**List open polls:**
```bash
curl "http://localhost:8080/api/polls?status=open&page=0&size=10"
```

**WebSocket (using wscat):**
```bash
wscat -c ws://localhost:8080/ws/polls/FT2024/results
```

### Error Response Format

All errors follow a consistent format:
```json
{
  "status": 404,
  "error": "Not Found",
  "message": "Poll not found with code: INVALID",
  "timestamp": "2024-06-15T14:23:01Z"
}
```

---

## Concurrency Strategy

The vote-switching scenario is the core concurrency challenge. Here's how we handle it:

### Pessimistic Locking with Database Transactions

1. **`SELECT FOR UPDATE`** on the vote row: When a user casts/changes a vote, we first lock their existing vote row (if any) using `SELECT ... FOR UPDATE`. This serializes concurrent requests from the **same user** on the **same poll**.

2. **Atomic SQL Updates** for vote counts: `UPDATE poll_options SET vote_count = vote_count + 1` is inherently atomic at the database level. Different users voting concurrently on the same poll don't block each other (they update different rows, or the DB serializes the atomic counter updates efficiently).

3. **Single Transaction**: The entire vote-switch operation (decrement old option count → increment new option count → update vote record) runs within a single `@Transactional` method. If any step fails, the entire transaction rolls back.

4. **CHECK constraint**: `vote_count >= 0` prevents negative counts even if a race condition somehow bypasses application logic.

### Race Condition Scenarios

| Scenario | Handling |
|----------|----------|
| Same user, two rapid clicks | `SELECT FOR UPDATE` serializes: second request waits for first to commit |
| Hundreds of users, same poll | Atomic `UPDATE ... SET count = count + 1` - MySQL InnoDB handles row-level locking efficiently |
| Same user, vote + retract simultaneously | `SELECT FOR UPDATE` on vote row serializes both operations |
| Vote on poll that just expired | Poll status is checked within the transaction after fetching |

---

## Caching Strategy

### What's Cached

| Data | Cache Key | TTL | Strategy |
|------|-----------|-----|----------|
| Poll metadata (question, options, status) | `poll:metadata:{code}` | 5 minutes | Cache-aside with TTL |
| Poll results (vote counts) | `poll:results:{code}` | 10 seconds | **Invalidate-on-write** |

### Cache Invalidation on Vote Switch

When a user switches their vote:

1. The vote-switch executes atomically in the database.
2. After the transaction commits, `cacheService.evictPollResults(pollCode)` **invalidates** the cached results.
3. The next results fetch misses the cache and reads fresh data from the database.

**Why invalidate-and-refetch instead of update-in-place?**

- **Simplicity**: Invalidation is simpler and less error-prone. In-place cache updates would require computing exact deltas and handling edge cases (concurrent invalidations, partial updates).
- **Consistency**: With invalidation, the cache always reflects the database truth. In-place updates could drift if a Redis operation fails silently.
- **Trade-off**: There's a brief cache miss after each vote, causing one extra DB read. This is acceptable because votes are infrequent relative to result views, and the 10-second TTL limits the miss window.

### Cache Miss Behavior

If Redis is unavailable, the application degrades gracefully by reading directly from MySQL. All cache operations are wrapped in try-catch blocks that log warnings but don't fail the request.

---

## Real-Time Delivery (WebSocket)

### Protocol

- Clients connect to `ws://host/ws/polls/{code}/results`
- The server pushes `VOTE_UPDATE` messages whenever a vote is cast, changed, or retracted
- Messages include **delta changes** so vote switches appear as a single atomic update

### Atomic Broadcast

When a vote switches from Option A to Option B, clients receive **one message** with both changes:

```json
{
  "type": "VOTE_UPDATE",
  "pollCode": "FT2024",
  "changes": [
    { "optionId": "opt_001a", "votes": 86, "delta": -1 },
    { "optionId": "opt_001b", "votes": 39, "delta": +1 }
  ],
  "totalVotes": 142,
  "timestamp": "2024-06-15T14:23:05Z"
}
```

This is not two separate events. The broadcast service constructs the complete delta list and sends it as a single WebSocket frame.

### Session Management

- Sessions are tracked per poll code using `ConcurrentHashMap<String, Set<WebSocketSession>>`
- `CopyOnWriteArraySet` is used for thread-safe iteration during broadcasts
- Dead sessions are detected during broadcast and automatically cleaned up
- `synchronized(session)` prevents concurrent writes to the same WebSocket session

---

## Rate Limiting

The vote endpoint uses **Bucket4j** token-bucket rate limiting:

- **30 votes per minute** per user (configurable via `polling.rate-limit.votes-per-minute`)
- Returns HTTP 429 (Too Many Requests) when exceeded
- In-memory buckets per userId using `ConcurrentHashMap`

---

## Running Tests

```bash
mvn test
```

Tests use H2 in-memory database and mock Redis, covering:
- New vote casting
- Atomic vote switching (decrement + increment)
- Idempotent same-option voting
- Closed/expired poll rejection
- Invalid option validation
- Vote retraction
- User vote retrieval

---

## Load Testing

```bash
./load-test.sh http://localhost:8080
```

The script:
1. Sends 50 concurrent initial votes
2. 30% of users switch their vote
3. 10% of users retract their vote
4. Compares expected vs actual totals from the API

---

## Scaling to 10K Concurrent Viewers

To support 10K concurrent WebSocket viewers on a single poll:

1. **Horizontal scaling with sticky sessions**: Deploy multiple app instances behind a load balancer. WebSocket connections use sticky sessions (e.g., by connection ID). Each instance maintains its own WebSocket session registry.

2. **Redis Pub/Sub for cross-instance broadcast**: When a vote occurs on Instance A, publish the update to a Redis Pub/Sub channel (`poll:updates:{code}`). All instances subscribe to this channel and broadcast to their local WebSocket sessions. This ensures all 10K viewers get the update regardless of which instance they're connected to.

3. **Connection pooling**: Use Netty or a non-blocking I/O framework for WebSocket handling. Spring WebSocket with Tomcat can handle ~5K connections per instance, so 2-3 instances would cover 10K.

4. **Debounce/batch broadcasts**: If votes come in bursts, batch updates over a 100ms window and send one aggregated message instead of individual updates. This reduces WebSocket frame overhead.

5. **CDN for poll metadata**: Serve poll details and results snapshots via CDN with short TTLs (5-10s). Only the WebSocket channel needs real-time delivery.

---

## Assumptions & Trade-offs

1. **No authentication**: `userId` is passed in request body or `X-User-Id` header. In production, this would come from a JWT or session.

2. **Denormalized vote counts**: We maintain `vote_count` on `poll_options` rather than counting from the `votes` table. This trades write complexity for read performance (O(1) vs O(n) aggregation).

3. **Cache invalidation over update-in-place**: We invalidate the Redis cache on vote change rather than atomically updating it. This prioritizes consistency over latency (one cache miss per vote).

4. **In-memory rate limiting**: Bucket4j buckets are in-memory, so they reset on restart and don't work across instances. For production, use Redis-backed rate limiting.

5. **Single-instance WebSocket**: The current broadcast is in-process. For multi-instance deployment, Redis Pub/Sub would be needed (described in scaling section).

6. **Pessimistic over optimistic locking**: We use `SELECT FOR UPDATE` rather than optimistic locking (version column). This avoids retry logic at the cost of brief lock contention, which is acceptable since user-level lock scope is narrow.

---

## Bonus Items Completed

- [x] Rate limiting on vote endpoint (Bucket4j, 30/min per user)
- [x] Dockerized setup with docker-compose (app + MySQL + Redis)
- [x] Load test script (`load-test.sh`)
- [x] Unit tests for vote-switch atomicity
- [x] System design note for 10K concurrent viewers
