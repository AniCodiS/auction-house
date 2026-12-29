# 🔨 Auction House

A backend for live auctions, built with Java 21, Spring Boot and PostgreSQL. People put money in a wallet, start auctions and bid on them. When an auction ends, the winner pays the seller automatically.

It sounds simple, until many people bid on the same item in the last second. Then the hard part starts: there must be exactly one winner, and no money may be created or lost.

## 💡 Why I built this

I wanted to understand what a database really does when many people change the same data at once. Adding `@Transactional` is easy. Knowing what it protects you from, and what it doesn't, is harder. Auctions are a good way to learn it, because there is money involved and everyone wants the same row at the same moment.

## ✨ What it does

- 💰 **Wallet:** every movement of money is recorded as a transfer from one account to another, so money never appears or disappears
- 🙋 **Bidding:** a bid reserves the bidder's money, and it is released as soon as someone bids higher
- ⏰ **Automatic closing:** when the time is up, the winner's money goes to the seller, exactly once
- 🔁 **Safe retries:** sending the same request twice never bids or pays twice
- 🔐 **API with login:** register, log in, and do all of this over HTTP

## 🔄 What happens when you bid

All of this is one transaction. If any step fails, everything is undone.

1. Lock the auction, so that other bids on it wait their turn
2. Check whether this request was already handled
3. Check the rules: is the auction open, is the bid high enough, is the bidder not the seller?
4. Give the previous highest bidder their money back
5. Save the bid and reserve the new bidder's money

## 🧠 What I learned

### Isolation levels

A transaction makes sure that all of its changes happen, or none of them. It does not automatically protect you from **other transactions running at the same time**. How much you are protected depends on the isolation level. In PostgreSQL:

| Isolation level | What it gives you | What can still go wrong |
|---|---|---|
| Read uncommitted | The same as read committed, in PostgreSQL | |
| Read committed (default) | You never see changes that aren't committed | Two queries in one transaction can see different data |
| Repeatable read | The whole transaction sees the data as it was at one moment | Two transactions can each make a valid change that is wrong together (write skew) |
| Serializable | The result is as if transactions ran one after another | Some transactions fail and must be retried |

This project uses **read committed with explicit row locks**. I chose it because all bids on an auction compete for one known row. Locking that row makes them wait for a moment, while a stricter level would make many of them fail and retry.

### Lost updates

If two requests read the same balance and both write a new one, one of the changes disappears. The fix is to take the lock **before** reading, not only before writing.

### Pessimistic and optimistic locking

Pessimistic locking makes others wait. Optimistic locking lets everyone continue and rejects whoever finishes second. Optimistic is a good fit when conflicts are rare. In the last second of an auction they are not, so this project uses pessimistic locks.

### Deadlocks

Two transactions that lock the same rows in opposite orders can wait for each other forever. It happened here with bids on two different auctions, and a test reproduces it. The fix is to always lock in the same order.

### Indexes

An index is not always faster. With a million auctions, a normal index made one query slower (185 ms instead of 123 ms), because almost every row matched. A partial index that contains only active auctions brought it under 1 ms.

### Sharing work

With `SKIP LOCKED`, several copies of the app can close auctions together. Each one skips what another is already working on, instead of waiting for it.

## 📊 Load and failure tests

50 people bid as fast as they can for 20 seconds. The app, PostgreSQL and the load generator all ran on one MacBook Air, so these numbers compare the two cases. They don't show the limit of a real server.

| | Everyone on 1 auction | Spread over 100 auctions |
|---|---|---|
| Bids answered per second | 154 | 333 |
| Bids accepted per second | 102 | 314 |
| Half of the bids answered within | 327 ms | 134 ms |
| 95% of the bids answered within | 546 ms | 303 ms |
| Errors | 0 | 0 |

All bids on one auction wait for the same lock, so they go through one at a time. While a bid waits, a higher one often gets in first, and about a third of the bids were outbid that way. Different auctions don't wait for each other. That is the price of always having the right winner, and it is only paid on the most popular auctions.

**💥 What if the app crashes?** Another test ends 2000 auctions at once while two copies of the app are running, and kills both with `kill -9` in the middle of closing them. After a restart, the remaining auctions were closed and every seller was paid exactly once.

After every run, [one SQL query](load-tests/check-money.sql) checks that all balances add up to zero, that they match the recorded transfers, and that every closed auction was paid once. It found no problems.

## 🚀 Run it

You need Java 21 and Docker.

```bash
export JWT_SECRET=$(openssl rand -base64 32)
./mvnw spring-boot:run
```

`JWT_SECRET` is the key for signing login tokens. The app doesn't start without it. Keep the same value to keep tokens valid after a restart, and give every instance the same value.

This also starts PostgreSQL from `compose.yaml`. Check that the app is up at <http://localhost:8080/actuator/health>.

## 🧪 Try the API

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

## ✅ Test it

```bash
./mvnw verify
```

The tests start their own temporary PostgreSQL container. Some of them send many bids at the same moment, to check that there is still one winner and that no money is lost.

The load and failure tests need [k6](https://k6.io) (`brew install k6`) and use their own database:

```bash
bash load-tests/load-test.sh
bash load-tests/failure-test.sh
```
