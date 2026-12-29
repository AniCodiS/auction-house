#!/usr/bin/env bash
# Measures how many bids per second the app handles, on one popular auction and spread over many.
source "$(dirname "$0")/common.sh"

prepare
start_app 8080

echo "Warming up (up to a minute)..."
k6 run --quiet --no-usage-report -e AUCTIONS=20 -e DURATION=10s load-tests/bids.js >/dev/null

for auctions in 1 100; do
  echo "Bidding on $auctions auction(s)..."
  k6 run --quiet --no-usage-report -e AUCTIONS=$auctions load-tests/bids.js
  check_money
done
