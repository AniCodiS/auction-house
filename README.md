# Auction House

> **In progress.** The wallet, bidding and auction closing work and are tested. There is no HTTP API yet.

A live auction backend where bidding reserves real balances in a double-entry wallet. The hard part is staying correct when many people bid on the same item in its last second: one winner, and no money created or lost.

## Features

- [x] Double-entry wallet with available and reserved balances
- [x] Bidding, safe under concurrent requests
- [x] Idempotent bid requests
- [x] Automatic closing that pays the seller exactly once
- [ ] Live prices across two app instances
- [ ] Load and failure test results

## Run it

You need Java 21 and Docker.

```bash
./mvnw spring-boot:run
```

This also starts PostgreSQL from `compose.yaml`. Check that the app is up at <http://localhost:8080/actuator/health>.

## Test it

```bash
./mvnw verify
```

The tests start their own temporary PostgreSQL container.
