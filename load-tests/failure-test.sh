#!/usr/bin/env bash
# Kills two copies of the app while they close 2000 auctions, and checks that no money is lost.
source "$(dirname "$0")/common.sh"

closed() {
  query "SELECT count(*) FROM auctions WHERE state = 'CLOSED'"
}

wait_until_closed() {
  for _ in $(seq 600); do
    [ "$(closed)" -ge "$1" ] && return
    sleep 0.1
  done
  echo "Only $(closed) auctions were closed. See $LOGS"
  exit 1
}

prepare
start_app 8080
FIRST=$APP_PID
start_app 8081
SECOND=$APP_PID

echo "Creating 2000 auctions and bidding on them..."
k6 run --quiet --no-usage-report -e AUCTIONS=2000 load-tests/bids.js

echo "All auctions end now."
query "UPDATE auctions SET end_time = now()" >/dev/null

wait_until_closed 300
kill -9 "$FIRST"
echo "Killed the first copy after $(closed) auctions."
check_money

wait_until_closed 1000
kill -9 "$SECOND"
echo "Killed the second copy after $(closed) auctions. Nothing is running now."
check_money

echo "Starting the app again..."
start_app 8080
wait_until_closed 2000
echo "All $(closed) auctions are closed."
check_money
