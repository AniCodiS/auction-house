# Shared by the test scripts. They use their own database, so your normal data is not touched.
set -euo pipefail
cd "$(dirname "$0")/.."

DATABASE=auction_house_load
LOGS=target/load-tests
if [ -z "${PSQL:-}" ]; then
  PSQL="docker compose exec -T postgres psql -U auction"
  START_DATABASE="docker compose up -d --quiet-pull postgres"
fi
MVN=${MVN:-./mvnw}
export SPRING_DATASOURCE_URL=${SPRING_DATASOURCE_URL:-jdbc:postgresql://localhost:5432/$DATABASE}
export SPRING_DATASOURCE_USERNAME=${SPRING_DATASOURCE_USERNAME:-auction}
export SPRING_DATASOURCE_PASSWORD=${SPRING_DATASOURCE_PASSWORD:-auction}
JWT_SECRET=$(openssl rand -base64 32)
export JWT_SECRET

APP_PIDS=""
trap 'kill $APP_PIDS 2>/dev/null || true' EXIT

query() {
  $PSQL -d "$DATABASE" -At -v ON_ERROR_STOP=1 -c "$1" </dev/null
}

prepare() {
  command -v k6 >/dev/null || { echo "Install k6 first: brew install k6"; exit 1; }
  echo "Building the app and creating an empty database..."
  mkdir -p "$LOGS"
  ${START_DATABASE:-true}
  $MVN -q -DskipTests package
  for _ in $(seq 20); do
    $PSQL -d postgres -c "SELECT 1" </dev/null >/dev/null 2>&1 && break
    sleep 1
  done
  $PSQL -d postgres -q -c "DROP DATABASE IF EXISTS $DATABASE WITH (FORCE)" </dev/null
  $PSQL -d postgres -q -c "CREATE DATABASE $DATABASE" </dev/null
}

# Starts one copy of the app on the given port and puts its process ID into APP_PID.
start_app() {
  # 7 means that nothing is listening. A frozen app doesn't answer at all, so don't wait for it forever.
  local status=0
  curl -s --max-time 2 "localhost:$1" >/dev/null || status=$?
  if [ "$status" -ne 7 ]; then
    echo "Something is already running on port $1. Stop it first."
    exit 1
  fi
  java -jar target/auction-house-0.0.1-SNAPSHOT.jar --server.port="$1" >>"$LOGS/app-$1.log" 2>&1 &
  APP_PID=$!
  disown # Keeps bash from printing a message when the app is killed.
  APP_PIDS="$APP_PIDS $APP_PID"
  for _ in $(seq 120); do
    curl -sf --max-time 2 "localhost:$1/actuator/health" >/dev/null && return
    kill -0 "$APP_PID" 2>/dev/null || break
    sleep 0.5
  done
  echo "The app did not start. See $LOGS/app-$1.log"
  exit 1
}

check_money() {
  local problems
  problems=$($PSQL -d "$DATABASE" -At -v ON_ERROR_STOP=1 <load-tests/check-money.sql)
  if [ -n "$problems" ]; then
    echo "  ❌ The money doesn't add up:"
    echo "$problems"
    exit 1
  fi
  echo "  ✅ The money adds up"
}
