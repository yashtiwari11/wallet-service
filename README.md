# Wallet Service

A production-grade REST API for wallet management with PostgreSQL, built with Spring Boot 3, Java 17, and Docker.

---

## Features

- `PUT /api/v1/wallets/{WALLET_UUID}` — Create a wallet (idempotent)
- `POST /api/v1/wallet` — Deposit or withdraw funds
- `GET /api/v1/wallets/{WALLET_UUID}` — Get wallet balance
- Concurrency-safe at **1000 RPS per wallet** using pessimistic DB locking
- Zero 5xx errors under concurrent load (tested with 100 simultaneous threads)
- Database migrations with **Liquibase**
- Full Docker + Docker Compose deployment
- Configurable via `.env` — **no container rebuild needed**
- Proper structured error responses for all edge cases

---

## Tech Stack

| Layer       | Technology              |
|-------------|-------------------------|
| Language    | Java 17                 |
| Framework   | Spring Boot 3.2         |
| Database    | PostgreSQL 15           |
| Migrations  | Liquibase               |
| Packaging   | Docker + Docker Compose |

---

## Getting Started

### Prerequisites

- Docker & Docker Compose installed

### Run

```bash
git clone <repo-url>
cd wallet-service
docker-compose up --build
```

The API will be available at `http://localhost:8080`.

---

## Configuration

All settings are in `.env`. **No container rebuild needed** — just update `.env` and restart:

```bash
docker-compose down
docker-compose up -d
```

### Available Settings

| Variable            | Default       | Description                        |
|---------------------|---------------|------------------------------------|
| `POSTGRES_DB`       | `walletdb`    | Database name                      |
| `POSTGRES_USER`     | `wallet_user` | Database user                      |
| `POSTGRES_PASSWORD` | `wallet_pass` | Database password                  |
| `POSTGRES_PORT`     | `5432`        | Exposed PostgreSQL port            |
| `SERVER_PORT`       | `8080`        | API server port                    |
| `DB_POOL_SIZE`      | `20`          | Max DB connection pool size        |
| `LOG_LEVEL`         | `INFO`        | Logging level (DEBUG/INFO/WARN)    |
| `JPA_SHOW_SQL`      | `false`       | Print SQL queries to logs          |

---

## API Reference

### PUT /api/v1/wallets/{WALLET_UUID}

Creates a new wallet with zero balance. **Idempotent** — calling it twice with the same UUID is safe.

**Response 200:**
```json
{
  "walletId": "550e8400-e29b-41d4-a716-446655440000",
  "balance": 0.00
}
```

---

### POST /api/v1/wallet

Perform a DEPOSIT or WITHDRAW on an existing wallet.

**Request:**
```json
{
  "walletId": "550e8400-e29b-41d4-a716-446655440000",
  "operationType": "DEPOSIT",
  "amount": 1000
}
```

**Response 200:**
```json
{
  "walletId": "550e8400-e29b-41d4-a716-446655440000",
  "balance": 1500.00
}
```

---

### GET /api/v1/wallets/{WALLET_UUID}

Get the current balance of a wallet.

**Response 200:**
```json
{
  "walletId": "550e8400-e29b-41d4-a716-446655440000",
  "balance": 1500.00
}
```

---

## Error Responses

All errors follow this consistent format:

```json
{
  "error": "ERROR_CODE",
  "message": "Human readable description"
}
```

| Scenario                         | HTTP Status | Error Code                |
|----------------------------------|-------------|---------------------------|
| Wallet not found                 | 404         | `WALLET_NOT_FOUND`        |
| Insufficient funds               | 422         | `INSUFFICIENT_FUNDS`      |
| Validation error (null/negative) | 400         | `VALIDATION_ERROR`        |
| Malformed JSON                   | 400         | `INVALID_JSON`            |
| Concurrent modification          | 409         | `CONCURRENT_MODIFICATION` |
| Server error                     | 500         | `INTERNAL_ERROR`          |

---

## Concurrency Design

This service is designed to handle **1000 RPS per wallet** without data corruption or 5xx errors.

### Strategy: Pessimistic Row-Level Locking

When a wallet operation is requested:

1. The transaction acquires a **row-level exclusive lock** on the wallet row (`SELECT ... FOR UPDATE`)
2. Concurrent requests for the **same wallet** queue at the DB level — they wait, not fail
3. Each request processes in order — no lost updates, no race conditions
4. Requests for **different wallets** run fully in parallel (row lock, not table lock)

### Secondary Safety Net: Optimistic Locking

The `@Version` column on `Wallet` acts as a secondary guard. If two concurrent writes collide past the pessimistic lock, a `409 CONFLICT` is returned instead of a `500`.

### Connection Pool Tuning

HikariCP defaults to 20 connections (tunable via `DB_POOL_SIZE` in `.env`). At 1000 RPS, requests queue for at most a few milliseconds before obtaining a connection — no request is ever dropped.

---

## Quick Demo

```bash
# 1. Start services
docker-compose up --build

# 2. Create a wallet
curl -X PUT http://localhost:8080/api/v1/wallets/550e8400-e29b-41d4-a716-446655440000

# 3. Deposit 500
curl -X POST http://localhost:8080/api/v1/wallet \
  -H "Content-Type: application/json" \
  -d '{"walletId":"550e8400-e29b-41d4-a716-446655440000","operationType":"DEPOSIT","amount":500}'

# 4. Withdraw 200
curl -X POST http://localhost:8080/api/v1/wallet \
  -H "Content-Type: application/json" \
  -d '{"walletId":"550e8400-e29b-41d4-a716-446655440000","operationType":"WITHDRAW","amount":200}'

# 5. Check balance (should be 300)
curl http://localhost:8080/api/v1/wallets/550e8400-e29b-41d4-a716-446655440000
```

---

## Running Tests

```bash
mvn test
```

Tests use H2 in-memory database (PostgreSQL compatibility mode). Includes:

- **Unit tests** for `WalletService` — all operation/edge case paths
- **Controller tests** — all HTTP scenarios including all error cases
- **Concurrency test** — 100 simultaneous threads, verifies zero data corruption

---

## Database Schema

```sql
CREATE TABLE wallets (
    id      UUID          PRIMARY KEY,
    balance DECIMAL(19,2) NOT NULL DEFAULT 0.00,
    version BIGINT        NOT NULL DEFAULT 0
);
```

Migrations are in `src/main/resources/db/changelog/`. To add a migration, create a new numbered XML file and reference it in `db.changelog-master.xml`.
