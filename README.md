# Auction House

> **In progress.** The wallet, bidding, auction closing and the HTTP API work and are tested.

A live auction backend where bidding reserves real balances in a double-entry wallet. The hard part is staying correct when many people bid on the same item in its last second: one winner, and no money created or lost.

## Features

- [x] Double-entry wallet with available and reserved balances
- [x] Bidding, safe under concurrent requests
- [x] Idempotent bid requests
- [x] Automatic closing that pays the seller exactly once
- [x] HTTP API with login
- [ ] Live prices across two app instances
- [ ] Load and failure test results

## Run it

You need Java 21 and Docker.

```bash
export JWT_SECRET=$(openssl rand -base64 32)
./mvnw spring-boot:run
```

`JWT_SECRET` is the key for signing login tokens. The app doesn't start without it. Keep the same value to keep tokens valid after a restart, and give every instance the same value.

This also starts PostgreSQL from `compose.yaml`. Check that the app is up at <http://localhost:8080/actuator/health>.

## Try the API

| Request | What it does | Login |
|---|---|---|
| `POST /api/register` | Create a user with an empty wallet | no |
| `POST /api/login` | Get a token | no |
| `GET /api/wallet` | See available and reserved money | yes |
| `POST /api/wallet/deposits` | Add practice money | yes |
| `POST /api/auctions` | Start an auction | yes |
| `GET /api/auctions` | List active auctions, ending soonest first, 20 at a time | no |
| `GET /api/auctions/{id}` | See an auction and its highest bid | no |
| `POST /api/auctions/{id}/bids` | Place a bid | yes |

```bash
curl -X POST localhost:8080/api/register -H 'Content-Type: application/json' \
  -d '{"name": "Alice", "email": "alice@example.com", "password": "correct horse"}'

curl -X POST localhost:8080/api/login -H 'Content-Type: application/json' \
  -d '{"email": "alice@example.com", "password": "correct horse"}'

curl -X POST localhost:8080/api/wallet/deposits -H 'Content-Type: application/json' \
  -H "Authorization: Bearer $TOKEN" -H "Idempotency-Key: $(uuidgen)" \
  -d '{"amountCents": 10000}'
```

To get the next page of auctions, send the end time and ID of the last one you received: `GET /api/auctions?lastEndTime=2027-01-05T18:00:00Z&lastId=20`.

Deposits and bids need an `Idempotency-Key` header with a new random value for each one. If a request is sent twice with the same key, it only takes effect once.

## Test it

```bash
./mvnw verify
```

The tests start their own temporary PostgreSQL container.
