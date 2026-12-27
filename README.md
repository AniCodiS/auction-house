# Auction House

> **In progress.** So far this is only the project setup. No features are built yet.

A live auction backend where bidding reserves real balances in a double-entry wallet. The hard part is staying correct when many people bid on the same item in its last second: one winner, and no money created or lost.

## Planned

- [ ] Double-entry wallet with available and reserved balances
- [ ] Bidding, safe under concurrent requests
- [ ] Idempotent bid requests
- [ ] Automatic closing that pays the seller exactly once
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
