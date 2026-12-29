-- Lists every problem with the money. No rows means that everything adds up.

-- 1. All balances together must be zero: money only moves between accounts.
SELECT 'All balances together should be 0, but are ' || sum(balance_cents) AS problem
FROM accounts
HAVING sum(balance_cents) <> 0

UNION ALL

-- 2. Every balance must match the transfers in and out of that account.
SELECT 'Account ' || a.id || ' has ' || a.balance_cents || ', but its transfers add up to ' || coalesce(t.total, 0)
FROM accounts a
         LEFT JOIN (SELECT account_id, sum(amount) AS total
                    FROM (SELECT to_account_id AS account_id, amount_cents AS amount FROM transfers
                          UNION ALL
                          SELECT from_account_id, -amount_cents FROM transfers) moves
                    GROUP BY account_id) t ON t.account_id = a.id
WHERE a.balance_cents <> coalesce(t.total, 0)

UNION ALL

-- 3. Reserved money must be exactly the user's winning bids on auctions that are still active.
SELECT 'User ' || a.user_id || ' has ' || a.balance_cents || ' reserved, but is winning ' || coalesce(w.total, 0)
FROM accounts a
         LEFT JOIN (SELECT b.bidder_id, sum(b.amount_cents) AS total
                    FROM auctions
                             JOIN bids b ON b.id = auctions.highest_bid_id
                    WHERE auctions.state = 'ACTIVE'
                    GROUP BY b.bidder_id) w ON w.bidder_id = a.user_id
WHERE a.type = 'RESERVE'
  AND a.balance_cents <> coalesce(w.total, 0)

UNION ALL

-- 4. Every auction that closed with a bid must be paid exactly once, and an active one not at all.
SELECT 'Auction ' || au.id || ' is ' || au.state || ', but was paid ' || count(t.id) || ' times'
FROM auctions au
         JOIN bids b ON b.id = au.highest_bid_id
         LEFT JOIN transfers t ON t.request_id = b.request_id AND t.type = 'PAY'
GROUP BY au.id, au.state
HAVING count(t.id) <> CASE WHEN au.state = 'CLOSED' THEN 1 ELSE 0 END;
