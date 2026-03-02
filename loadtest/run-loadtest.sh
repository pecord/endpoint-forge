#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
COMPOSE="docker compose -f $PROJECT_DIR/docker-compose.yml -f $SCRIPT_DIR/docker-compose.loadtest.yml"

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m'

usage() {
  echo "Usage: $0 [baseline|ramp|stress|burst|capacity|all]"
  echo ""
  echo "Scenarios:"
  echo "  baseline  — Steady state, 2 VUs, 3 min (default generator)"
  echo "  ramp      — 1→30 VUs over 3 min (default generator)"
  echo "  stress    — Pipeline stress: 200 events/200ms, 2 background VUs, 5 min"
  echo "  burst     — Sudden spike: 200 events/200ms, 0→20→0 VUs, 2 min"
  echo "  capacity  — Progressive load ramp (5→200 req/s), capacity report + SLO eval"
  echo "  all       — Run all scenarios sequentially"
  exit 1
}

wait_healthy() {
  echo -e "${CYAN}Waiting for app to be healthy...${NC}"
  local retries=60
  while [ $retries -gt 0 ]; do
    if $COMPOSE exec -T app wget -q --spider http://localhost:8080/actuator/health 2>/dev/null; then
      echo -e "${GREEN}App is healthy${NC}"
      return 0
    fi
    retries=$((retries - 1))
    sleep 2
  done
  echo -e "${RED}App did not become healthy in time${NC}"
  return 1
}

start_stack() {
  local events_per_batch="${1:-10}"
  local batch_interval_ms="${2:-2000}"

  echo -e "${CYAN}Starting stack (events_per_batch=$events_per_batch, interval=${batch_interval_ms}ms)...${NC}"
  LT_EVENTS_PER_BATCH="$events_per_batch" LT_BATCH_INTERVAL_MS="$batch_interval_ms" \
    $COMPOSE up -d --build --wait 2>&1 | tail -5
  wait_healthy
  # Let the pipeline warm up
  echo -e "${YELLOW}Warming up pipeline (15s)...${NC}"
  sleep 15
}

stop_stack() {
  echo -e "${CYAN}Stopping stack...${NC}"
  $COMPOSE down -v --remove-orphans 2>&1 | tail -3
}

run_k6() {
  local script="$1"
  local name="$2"
  echo ""
  echo -e "${CYAN}═══════════════════════════════════════════════════${NC}"
  echo -e "${CYAN}  Running: ${name}${NC}"
  echo -e "${CYAN}  Script:  ${script}${NC}"
  echo -e "${CYAN}═══════════════════════════════════════════════════${NC}"
  echo ""

  $COMPOSE run --rm k6 run "/scripts/scripts/$script" || true
}

evaluate() {
  echo ""
  echo -e "${CYAN}═══════════════════════════════════════════════════${NC}"
  echo -e "${CYAN}  Evaluating SLOs via Prometheus${NC}"
  echo -e "${CYAN}═══════════════════════════════════════════════════${NC}"
  bash "$SCRIPT_DIR/evaluate.sh"
}

run_baseline() {
  start_stack 10 2000
  run_k6 "api-baseline.js" "Baseline (steady state, 2 VUs, 3 min)"
  evaluate
  stop_stack
}

run_ramp() {
  start_stack 10 2000
  run_k6 "api-ramp.js" "Ramp-Up (1→30 VUs, 3 min)"
  evaluate
  stop_stack
}

run_stress() {
  start_stack 200 200
  run_k6 "api-baseline.js" "Pipeline Stress (200 events/200ms, 2 VUs, 3 min)"
  evaluate
  stop_stack
}

run_burst() {
  start_stack 200 200
  run_k6 "api-burst.js" "Burst (200 events/200ms, spike to 20 VUs)"
  evaluate
  stop_stack
}

run_capacity() {
  start_stack 500 100
  run_k6 "capacity-test.js" "Capacity (progressive 5→200 req/s, 5000 evt/s pipeline)"
  echo ""
  echo -e "${CYAN}═══════════════════════════════════════════════════${NC}"
  echo -e "${CYAN}  Generating Capacity Report${NC}"
  echo -e "${CYAN}═══════════════════════════════════════════════════${NC}"
  REPORT_RANGE=10m bash "$SCRIPT_DIR/capacity-report.sh"
  evaluate
  stop_stack
}

SCENARIO="${1:-baseline}"

case "$SCENARIO" in
  baseline)  run_baseline ;;
  ramp)      run_ramp ;;
  stress)    run_stress ;;
  burst)     run_burst ;;
  capacity)  run_capacity ;;
  all)
    echo -e "${YELLOW}Running all load test scenarios sequentially${NC}"
    echo ""
    run_baseline
    echo ""
    run_ramp
    echo ""
    run_stress
    echo ""
    run_burst
    echo ""
    run_capacity
    echo ""
    echo -e "${GREEN}All scenarios complete.${NC}"
    ;;
  *) usage ;;
esac
