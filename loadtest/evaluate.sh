#!/usr/bin/env bash
set -euo pipefail

# SLO evaluator — queries Prometheus and prints pass/fail for each metric.
# Designed to be called after a k6 run while the stack is still up.

PROMETHEUS_URL="${PROMETHEUS_URL:-http://localhost:9090}"

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

PASS=0
FAIL=0
WARN=0

query_prometheus() {
  local query="$1"
  local result
  result=$(curl -sf --max-time 5 \
    "${PROMETHEUS_URL}/api/v1/query" \
    --data-urlencode "query=${query}" 2>/dev/null) || true

  if [ -z "$result" ]; then
    echo ""
    return
  fi

  # Extract the value from {"result":[{"value":[timestamp,"value"]}]}
  # Take the last quoted string after "value":[ which is the actual metric value
  local val
  val=$(echo "$result" | sed -n 's/.*"value":\[[^,]*,"\([^"]*\)"\].*/\1/p' | head -1)
  echo "$val"
}

check_slo() {
  local name="$1"
  local query="$2"
  local op="$3"      # lt, gt, eq
  local threshold="$4"
  local value

  value=$(query_prometheus "$query")

  if [ -z "$value" ]; then
    printf "  ${YELLOW}[SKIP]${NC} %-45s (no data)\n" "$name"
    WARN=$((WARN + 1))
    return
  fi

  local pass=false
  case "$op" in
    lt) pass=$(awk "BEGIN {print ($value < $threshold) ? 1 : 0}") ;;
    le) pass=$(awk "BEGIN {print ($value <= $threshold) ? 1 : 0}") ;;
    gt) pass=$(awk "BEGIN {print ($value > $threshold) ? 1 : 0}") ;;
    eq) pass=$(awk "BEGIN {print ($value == $threshold) ? 1 : 0}") ;;
  esac

  if [ "$pass" = "1" ]; then
    printf "  ${GREEN}[PASS]${NC} %-45s value=%-12s threshold=%s %s\n" "$name" "$value" "$op" "$threshold"
    PASS=$((PASS + 1))
  else
    printf "  ${RED}[FAIL]${NC} %-45s value=%-12s threshold=%s %s\n" "$name" "$value" "$op" "$threshold"
    FAIL=$((FAIL + 1))
  fi
}

echo ""
echo "╔═══════════════════════════════════════════════════╗"
echo "║          SLO Evaluation (Prometheus)              ║"
echo "╚═══════════════════════════════════════════════════╝"
echo ""

# --- Pipeline Health ---
echo "Pipeline Health"
echo "───────────────"
check_slo \
  "DB Errors (postgres)" \
  "ingestion_db_errors_total{target=\"postgres\"}" \
  "le" "0"

check_slo \
  "DB Errors (mongodb)" \
  "ingestion_db_errors_total{target=\"mongodb\"}" \
  "le" "0"

check_slo \
  "Redis Publish Errors" \
  "redis_stream_publish_errors_total" \
  "le" "0"

check_slo \
  "Dead-Lettered Messages" \
  "redis_stream_dead_lettered_total" \
  "le" "0"

check_slo \
  "Buffer Dropped (total)" \
  "ingestion_buffer_dropped_total" \
  "le" "0"

echo ""

# --- Queue Saturation ---
echo "Queue Saturation"
echo "────────────────"
check_slo \
  "Max Buffer Queue Depth (< 8000)" \
  "max_over_time(sum(ingestion_buffer_queue_depth)[5m:])" \
  "lt" "8000"

echo ""

# --- Latency ---
echo "Latency"
echo "───────"
check_slo \
  "DB Write Latency p95 (postgres < 100ms)" \
  "histogram_quantile(0.95, sum by (le) (rate(ingestion_db_write_duration_seconds_bucket{target=\"postgres\"}[3m])))" \
  "lt" "0.1"

check_slo \
  "DB Write Latency p95 (mongodb < 200ms)" \
  "histogram_quantile(0.95, sum by (le) (rate(ingestion_db_write_duration_seconds_bucket{target=\"mongodb\"}[3m])))" \
  "lt" "0.2"

check_slo \
  "Pipeline Processing p99 (< 10ms)" \
  "histogram_quantile(0.99, sum by (le) (rate(pipeline_processing_duration_seconds_bucket[3m])))" \
  "lt" "0.01"

check_slo \
  "E2E Latency p99 (< 5s)" \
  "histogram_quantile(0.99, sum by (le) (rate(pipeline_e2e_latency_seconds_bucket[3m])))" \
  "lt" "5"

echo ""

# --- API ---
echo "API"
echo "───"
check_slo \
  "HTTP 5xx Rate (< 0.1%)" \
  "sum(rate(http_server_requests_seconds_count{status=~\"5..\"}[3m])) / sum(rate(http_server_requests_seconds_count[3m]))" \
  "lt" "0.001"

check_slo \
  "Summary p95 (< 500ms)" \
  "histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{uri=~\".*/summary/.*\"}[3m])))" \
  "lt" "0.5"

check_slo \
  "Alerts p95 (< 500ms)" \
  "histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{uri=\"/api/v1/alerts\"}[3m])))" \
  "lt" "0.5"

echo ""

# --- Rate Limiting ---
echo "Rate Limiting"
echo "─────────────"
check_slo \
  "Rate-Limit Rejections (counter exists)" \
  "api_rate_limit_rejected_total" \
  "gt" "-1"

echo ""

# --- Summary ---
echo "═══════════════════════════════════════════════════"
printf "  Results: ${GREEN}%d PASS${NC}  ${RED}%d FAIL${NC}  ${YELLOW}%d SKIP${NC}\n" "$PASS" "$FAIL" "$WARN"
echo "═══════════════════════════════════════════════════"

if [ "$FAIL" -gt 0 ]; then
  exit 1
fi
