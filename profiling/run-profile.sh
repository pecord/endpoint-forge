#!/usr/bin/env bash
set -euo pipefail

# Flame Graph Profiler — one-command profiling with async-profiler.
#
# Usage:
#   ./profiling/run-profile.sh [baseline|ramp|stress|burst|capacity]
#
# Environment variables:
#   PROFILE_EVENT    — cpu, alloc, lock, wall  (default: cpu)
#   PROFILE_DURATION — seconds to profile      (default: 60)
#   SKIP_BUILD       — set to 1 to skip image rebuild

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

SCENARIO="${1:-baseline}"
PROFILE_EVENT="${PROFILE_EVENT:-cpu}"
PROFILE_DURATION="${PROFILE_DURATION:-60}"
SKIP_BUILD="${SKIP_BUILD:-0}"

COMPOSE_BASE="docker compose -f $PROJECT_DIR/docker-compose.yml"
COMPOSE_LT="$COMPOSE_BASE -f $PROJECT_DIR/loadtest/docker-compose.loadtest.yml"
COMPOSE="$COMPOSE_LT -f $SCRIPT_DIR/docker-compose.profile.yml"

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
BOLD='\033[1m'
NC='\033[0m'

OUTPUT_DIR="$SCRIPT_DIR/output"
mkdir -p "$OUTPUT_DIR"

TIMESTAMP=$(date +%Y%m%d-%H%M%S)
FLAMEGRAPH_FILE="flamegraph-${PROFILE_EVENT}-${SCENARIO}-${TIMESTAMP}.html"

echo ""
echo -e "${BOLD}╔═══════════════════════════════════════════════════════════════╗${NC}"
echo -e "${BOLD}║                    Flame Graph Profiler                       ║${NC}"
echo -e "${BOLD}╠═══════════════════════════════════════════════════════════════╣${NC}"
echo -e "${BOLD}║  Scenario:  ${SCENARIO}${NC}"
echo -e "${BOLD}║  Event:     ${PROFILE_EVENT}${NC}"
echo -e "${BOLD}║  Duration:  ${PROFILE_DURATION}s${NC}"
echo -e "${BOLD}║  Output:    ${FLAMEGRAPH_FILE}${NC}"
echo -e "${BOLD}╚═══════════════════════════════════════════════════════════════╝${NC}"
echo ""

# ─── Step 1: Build images ───────────────────────────────────────────

if [ "$SKIP_BUILD" != "1" ]; then
  echo -e "${CYAN}[1/6] Building production image...${NC}"
  docker compose -f "$PROJECT_DIR/docker-compose.yml" build app 2>&1 | tail -3

  echo -e "${CYAN}[1/6] Building profiling overlay...${NC}"
  $COMPOSE build app 2>&1 | tail -3
else
  echo -e "${YELLOW}[1/6] Skipping build (SKIP_BUILD=1)${NC}"
fi

# ─── Step 2: Start stack ────────────────────────────────────────────

echo -e "${CYAN}[2/6] Starting stack with profiling overlay...${NC}"

# Set generator settings based on scenario
case "$SCENARIO" in
  baseline)
    export LT_EVENTS_PER_BATCH=10
    export LT_BATCH_INTERVAL_MS=2000
    ;;
  ramp)
    export LT_EVENTS_PER_BATCH=10
    export LT_BATCH_INTERVAL_MS=2000
    ;;
  stress|capacity)
    export LT_EVENTS_PER_BATCH=200
    export LT_BATCH_INTERVAL_MS=200
    ;;
  burst)
    export LT_EVENTS_PER_BATCH=200
    export LT_BATCH_INTERVAL_MS=200
    ;;
  *)
    echo -e "${RED}Unknown scenario: $SCENARIO${NC}"
    echo "Usage: $0 [baseline|ramp|stress|burst|capacity]"
    exit 1
    ;;
esac

$COMPOSE up -d --wait 2>&1 | tail -5

# ─── Step 3: Wait for healthy + warmup ──────────────────────────────

echo -e "${CYAN}[3/6] Waiting for app to be healthy...${NC}"
retries=60
while [ $retries -gt 0 ]; do
  if $COMPOSE exec -T app wget -q --spider http://localhost:8080/actuator/health 2>/dev/null; then
    echo -e "${GREEN}App is healthy${NC}"
    break
  fi
  retries=$((retries - 1))
  sleep 2
done

if [ $retries -eq 0 ]; then
  echo -e "${RED}App did not become healthy. Dumping logs:${NC}"
  $COMPOSE logs app --tail 50
  $COMPOSE down -v --remove-orphans 2>/dev/null
  exit 1
fi

echo -e "${YELLOW}Warming up (15s)...${NC}"
sleep 15

# ─── Step 4: Find JVM PID and start profiler ────────────────────────

echo -e "${CYAN}[4/6] Starting async-profiler (event=${PROFILE_EVENT}, duration=${PROFILE_DURATION}s)...${NC}"

JVM_PID=$($COMPOSE exec -T app pgrep -f "java.*app.jar" | tr -d '\r' | head -1)
if [ -z "$JVM_PID" ]; then
  echo -e "${RED}Could not find JVM process${NC}"
  $COMPOSE down -v --remove-orphans 2>/dev/null
  exit 1
fi
echo -e "  JVM PID: ${JVM_PID}"

# Start profiler in background inside the container
$COMPOSE exec -T -d app /opt/async-profiler/bin/asprof \
  start \
  -e "$PROFILE_EVENT" \
  -d "$PROFILE_DURATION" \
  -f "/app/profiling-output/${FLAMEGRAPH_FILE}" \
  "$JVM_PID"

echo -e "${GREEN}Profiler started${NC}"

# ─── Step 5: Run k6 load test ───────────────────────────────────────

echo -e "${CYAN}[5/6] Running k6 scenario: ${SCENARIO}...${NC}"

K6_SCRIPT=""
case "$SCENARIO" in
  baseline) K6_SCRIPT="api-baseline.js" ;;
  ramp)     K6_SCRIPT="api-ramp.js" ;;
  stress)   K6_SCRIPT="api-baseline.js" ;;
  burst)    K6_SCRIPT="api-burst.js" ;;
  capacity) K6_SCRIPT="capacity-test.js" ;;
esac

$COMPOSE run --rm k6 run "/scripts/scripts/$K6_SCRIPT" || true

# Wait for profiler to finish if k6 completed before duration
ELAPSED=0
while [ $ELAPSED -lt $((PROFILE_DURATION + 10)) ]; do
  if [ -f "$OUTPUT_DIR/$FLAMEGRAPH_FILE" ] && [ -s "$OUTPUT_DIR/$FLAMEGRAPH_FILE" ]; then
    break
  fi
  sleep 5
  ELAPSED=$((ELAPSED + 5))
done

# ─── Step 6: Extract flame graph ────────────────────────────────────

echo -e "${CYAN}[6/6] Extracting flame graph...${NC}"

if [ -f "$OUTPUT_DIR/$FLAMEGRAPH_FILE" ] && [ -s "$OUTPUT_DIR/$FLAMEGRAPH_FILE" ]; then
  echo -e "${GREEN}Flame graph saved via bind mount: ${OUTPUT_DIR}/${FLAMEGRAPH_FILE}${NC}"
else
  # Fallback: docker cp (handles Docker Desktop edge cases)
  echo -e "${YELLOW}Bind mount output not found, trying docker cp...${NC}"
  CONTAINER_ID=$($COMPOSE ps -q app)
  if docker cp "${CONTAINER_ID}:/app/profiling-output/${FLAMEGRAPH_FILE}" "$OUTPUT_DIR/$FLAMEGRAPH_FILE" 2>/dev/null; then
    echo -e "${GREEN}Flame graph extracted via docker cp: ${OUTPUT_DIR}/${FLAMEGRAPH_FILE}${NC}"
  else
    echo -e "${RED}Could not extract flame graph. Check container logs.${NC}"
    $COMPOSE exec -T app ls -la /app/profiling-output/ 2>/dev/null || true
  fi
fi

# ─── Cleanup ─────────────────────────────────────────────────────────

echo ""
echo -e "${CYAN}Stopping stack...${NC}"
$COMPOSE down -v --remove-orphans 2>&1 | tail -3

if [ -f "$OUTPUT_DIR/$FLAMEGRAPH_FILE" ] && [ -s "$OUTPUT_DIR/$FLAMEGRAPH_FILE" ]; then
  SIZE=$(du -h "$OUTPUT_DIR/$FLAMEGRAPH_FILE" | cut -f1)
  echo ""
  echo -e "${GREEN}${BOLD}Done!${NC}"
  echo -e "  File: ${OUTPUT_DIR}/${FLAMEGRAPH_FILE} (${SIZE})"
  echo -e "  Open in browser to view the interactive flame graph."
else
  echo ""
  echo -e "${RED}Profiling completed but no output file was produced.${NC}"
  echo -e "  This can happen if the profiling duration exceeds the test duration."
  echo -e "  Try: PROFILE_DURATION=30 $0 $SCENARIO"
  exit 1
fi
