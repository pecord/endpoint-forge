#!/usr/bin/env bash
set -euo pipefail

# Capacity Report — queries Prometheus after a load test and prints a formatted
# terminal report quantifying pipeline throughput, DB/Redis/API performance,
# end-to-end latency, burst analysis, and capacity limits.

PROMETHEUS_URL="${PROMETHEUS_URL:-http://localhost:9090}"
R="${REPORT_RANGE:-5m}"

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
BOLD='\033[1m'
DIM='\033[2m'
NC='\033[0m'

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

  local val
  val=$(echo "$result" | sed -n 's/.*"value":\[[^,]*,"\([^"]*\)"\].*/\1/p' | head -1)
  echo "$val"
}

fmt_num() {
  local val="$1"
  local decimals="${2:-2}"
  if [ -z "$val" ] || [ "$val" = "NaN" ] || [ "$val" = "+Inf" ]; then
    echo "n/a"
    return
  fi
  printf "%.*f" "$decimals" "$val"
}

fmt_ms() {
  local val="$1"
  if [ -z "$val" ] || [ "$val" = "NaN" ] || [ "$val" = "+Inf" ]; then
    echo "n/a"
    return
  fi
  local ms
  ms=$(awk "BEGIN {printf \"%.1f\", $val * 1000}")
  echo "${ms}ms"
}

fmt_pct() {
  local val="$1"
  if [ -z "$val" ] || [ "$val" = "NaN" ]; then
    echo "n/a"
    return
  fi
  local pct
  pct=$(awk "BEGIN {printf \"%.1f\", $val * 100}")
  echo "${pct}%"
}

print_metric() {
  local label="$1"
  local value="$2"
  printf "  %-42s %s\n" "$label" "$value"
}

header() {
  echo ""
  echo -e "${BOLD}${CYAN}$1${NC}"
  echo -e "${DIM}$(printf '─%.0s' $(seq 1 ${#1}))${NC}"
}

echo ""
echo -e "${BOLD}╔═══════════════════════════════════════════════════════════════╗${NC}"
echo -e "${BOLD}║              Capacity Report  (window: ${R})                  ║${NC}"
echo -e "${BOLD}╚═══════════════════════════════════════════════════════════════╝${NC}"

# ─── 1. Pipeline Throughput ──────────────────────────────────────────

header "1. Pipeline Throughput"

gen_rate=$(query_prometheus "rate(pipeline_events_generated_total[${R}])")
proc_rate=$(query_prometheus "rate(pipeline_events_processed_total[${R}])")
filtered_rate=$(query_prometheus "rate(pipeline_events_filtered_total[${R}])")
dropped_rate=$(query_prometheus "rate(ingestion_buffer_dropped_total[${R}])")
gen_total=$(query_prometheus "pipeline_events_generated_total")
proc_total=$(query_prometheus "pipeline_events_processed_total")
proc_p50=$(query_prometheus "histogram_quantile(0.50, sum by (le) (rate(pipeline_processing_duration_seconds_bucket[${R}])))")
proc_p95=$(query_prometheus "histogram_quantile(0.95, sum by (le) (rate(pipeline_processing_duration_seconds_bucket[${R}])))")
proc_p99=$(query_prometheus "histogram_quantile(0.99, sum by (le) (rate(pipeline_processing_duration_seconds_bucket[${R}])))")

print_metric "Generated rate:" "$(fmt_num "$gen_rate") evt/s"
print_metric "Processed rate:" "$(fmt_num "$proc_rate") evt/s"
print_metric "Filtered rate:" "$(fmt_num "$filtered_rate") evt/s"
print_metric "Dropped rate:" "$(fmt_num "$dropped_rate") evt/s"
print_metric "Total generated:" "$(fmt_num "$gen_total" 0)"
print_metric "Total processed:" "$(fmt_num "$proc_total" 0)"
print_metric "Processing latency p50/p95/p99:" "$(fmt_ms "$proc_p50") / $(fmt_ms "$proc_p95") / $(fmt_ms "$proc_p99")"

# ─── 2. DB Write Performance ────────────────────────────────────────

header "2. DB Write Performance"

pg_rate=$(query_prometheus "rate(ingestion_db_writes_total{target=\"postgres\"}[${R}])")
mongo_rate=$(query_prometheus "rate(ingestion_db_writes_total{target=\"mongodb\"}[${R}])")
pg_p50=$(query_prometheus "histogram_quantile(0.50, sum by (le) (rate(ingestion_db_write_duration_seconds_bucket{target=\"postgres\"}[${R}])))")
pg_p95=$(query_prometheus "histogram_quantile(0.95, sum by (le) (rate(ingestion_db_write_duration_seconds_bucket{target=\"postgres\"}[${R}])))")
pg_p99=$(query_prometheus "histogram_quantile(0.99, sum by (le) (rate(ingestion_db_write_duration_seconds_bucket{target=\"postgres\"}[${R}])))")
mongo_p50=$(query_prometheus "histogram_quantile(0.50, sum by (le) (rate(ingestion_db_write_duration_seconds_bucket{target=\"mongodb\"}[${R}])))")
mongo_p95=$(query_prometheus "histogram_quantile(0.95, sum by (le) (rate(ingestion_db_write_duration_seconds_bucket{target=\"mongodb\"}[${R}])))")
mongo_p99=$(query_prometheus "histogram_quantile(0.99, sum by (le) (rate(ingestion_db_write_duration_seconds_bucket{target=\"mongodb\"}[${R}])))")
pg_errors=$(query_prometheus "ingestion_db_errors_total{target=\"postgres\"}")
mongo_errors=$(query_prometheus "ingestion_db_errors_total{target=\"mongodb\"}")
outbox_processed=$(query_prometheus "outbox_events_processed_total")
outbox_failed=$(query_prometheus "outbox_events_failed_total")
hikari_active=$(query_prometheus "max_over_time(hikaricp_connections_active[${R}])")
hikari_max=$(query_prometheus "hikaricp_connections_max")

print_metric "Postgres writes/sec:" "$(fmt_num "$pg_rate")"
print_metric "MongoDB writes/sec:" "$(fmt_num "$mongo_rate")"
print_metric "Postgres latency p50/p95/p99:" "$(fmt_ms "$pg_p50") / $(fmt_ms "$pg_p95") / $(fmt_ms "$pg_p99")"
print_metric "MongoDB latency p50/p95/p99:" "$(fmt_ms "$mongo_p50") / $(fmt_ms "$mongo_p95") / $(fmt_ms "$mongo_p99")"
print_metric "Postgres errors:" "$(fmt_num "$pg_errors" 0)"
print_metric "MongoDB errors:" "$(fmt_num "$mongo_errors" 0)"
print_metric "Outbox processed/failed:" "$(fmt_num "$outbox_processed" 0) / $(fmt_num "$outbox_failed" 0)"
print_metric "HikariCP peak active / max:" "$(fmt_num "$hikari_active" 0) / $(fmt_num "$hikari_max" 0)"

# ─── 3. Redis Performance ───────────────────────────────────────────

header "3. Redis Performance"

redis_pub_rate=$(query_prometheus "rate(redis_stream_published_total[${R}])")
redis_con_rate=$(query_prometheus "rate(redis_stream_consumed_total[${R}])")
redis_pub_p50=$(query_prometheus "histogram_quantile(0.50, sum by (le) (rate(redis_stream_publish_duration_seconds_bucket[${R}])))")
redis_pub_p95=$(query_prometheus "histogram_quantile(0.95, sum by (le) (rate(redis_stream_publish_duration_seconds_bucket[${R}])))")
redis_pub_p99=$(query_prometheus "histogram_quantile(0.99, sum by (le) (rate(redis_stream_publish_duration_seconds_bucket[${R}])))")
redis_errors=$(query_prometheus "redis_stream_publish_errors_total")
redis_dead=$(query_prometheus "redis_stream_dead_lettered_total")
redis_pub_total=$(query_prometheus "redis_stream_published_total")
redis_con_total=$(query_prometheus "redis_stream_consumed_total")

print_metric "Publish rate:" "$(fmt_num "$redis_pub_rate") evt/s"
print_metric "Consume rate:" "$(fmt_num "$redis_con_rate") evt/s"
print_metric "Publish latency p50/p95/p99:" "$(fmt_ms "$redis_pub_p50") / $(fmt_ms "$redis_pub_p95") / $(fmt_ms "$redis_pub_p99")"
print_metric "Publish errors:" "$(fmt_num "$redis_errors" 0)"
print_metric "Dead-lettered:" "$(fmt_num "$redis_dead" 0)"
print_metric "Total published/consumed:" "$(fmt_num "$redis_pub_total" 0) / $(fmt_num "$redis_con_total" 0)"

# ─── 4. API Performance ─────────────────────────────────────────────

header "4. API Performance"

summary_rps=$(query_prometheus "rate(http_server_requests_seconds_count{uri=~\".*/summary/.*\"}[${R}])")
alerts_rps=$(query_prometheus "rate(http_server_requests_seconds_count{uri=\"/api/v1/alerts\"}[${R}])")
summary_p50=$(query_prometheus "histogram_quantile(0.50, sum by (le) (rate(http_server_requests_seconds_bucket{uri=~\".*/summary/.*\"}[${R}])))")
summary_p95=$(query_prometheus "histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{uri=~\".*/summary/.*\"}[${R}])))")
summary_p99=$(query_prometheus "histogram_quantile(0.99, sum by (le) (rate(http_server_requests_seconds_bucket{uri=~\".*/summary/.*\"}[${R}])))")
alerts_p50=$(query_prometheus "histogram_quantile(0.50, sum by (le) (rate(http_server_requests_seconds_bucket{uri=\"/api/v1/alerts\"}[${R}])))")
alerts_p95=$(query_prometheus "histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{uri=\"/api/v1/alerts\"}[${R}])))")
alerts_p99=$(query_prometheus "histogram_quantile(0.99, sum by (le) (rate(http_server_requests_seconds_bucket{uri=\"/api/v1/alerts\"}[${R}])))")
http_5xx_rate=$(query_prometheus "sum(rate(http_server_requests_seconds_count{status=~\"5..\"}[${R}])) / sum(rate(http_server_requests_seconds_count[${R}]))")
rate_limit_rejections=$(query_prometheus "api_rate_limit_rejected_total")

print_metric "Summary req/sec:" "$(fmt_num "$summary_rps")"
print_metric "Alerts req/sec:" "$(fmt_num "$alerts_rps")"
print_metric "Summary latency p50/p95/p99:" "$(fmt_ms "$summary_p50") / $(fmt_ms "$summary_p95") / $(fmt_ms "$summary_p99")"
print_metric "Alerts latency p50/p95/p99:" "$(fmt_ms "$alerts_p50") / $(fmt_ms "$alerts_p95") / $(fmt_ms "$alerts_p99")"
print_metric "5xx error rate:" "$(fmt_pct "$http_5xx_rate")"
print_metric "Rate-limit rejections:" "$(fmt_num "$rate_limit_rejections" 0)"

# ─── 5. E2E Latency ─────────────────────────────────────────────────

header "5. End-to-End Latency"

e2e_p50=$(query_prometheus "histogram_quantile(0.50, sum by (le) (rate(pipeline_e2e_latency_seconds_bucket[${R}])))")
e2e_p95=$(query_prometheus "histogram_quantile(0.95, sum by (le) (rate(pipeline_e2e_latency_seconds_bucket[${R}])))")
e2e_p99=$(query_prometheus "histogram_quantile(0.99, sum by (le) (rate(pipeline_e2e_latency_seconds_bucket[${R}])))")
e2e_max=$(query_prometheus "max_over_time(histogram_quantile(0.999, sum by (le) (rate(pipeline_e2e_latency_seconds_bucket[${R}])))[${R}:])")

print_metric "p50:" "$(fmt_ms "$e2e_p50")"
print_metric "p95:" "$(fmt_ms "$e2e_p95")"
print_metric "p99:" "$(fmt_ms "$e2e_p99")"
print_metric "~max (p99.9):" "$(fmt_ms "$e2e_max")"

# ─── 6. Burst Analysis ──────────────────────────────────────────────

header "6. Burst Analysis"

max_queue=$(query_prometheus "max_over_time(sum(ingestion_buffer_queue_depth)[${R}:])")
current_queue=$(query_prometheus "sum(ingestion_buffer_queue_depth)")
buffer_capacity="40000"
dropped_total=$(query_prometheus "ingestion_buffer_dropped_total")
flush_rate=$(query_prometheus "rate(ingestion_buffer_flushes_total[${R}])")
fallback_writes=$(query_prometheus "ingestion_direct_writes_total")

print_metric "Max queue depth:" "$(fmt_num "$max_queue" 0)"
print_metric "Buffer capacity (4×10000):" "$buffer_capacity"
print_metric "Current queue depth:" "$(fmt_num "$current_queue" 0)"
print_metric "Dropped events (total):" "$(fmt_num "$dropped_total" 0)"
print_metric "Flush rate:" "$(fmt_num "$flush_rate") flushes/s"
print_metric "Fallback direct writes:" "$(fmt_num "$fallback_writes" 0)"

if [ -n "$max_queue" ] && [ "$max_queue" != "NaN" ]; then
  queue_pct=$(awk "BEGIN {printf \"%.1f\", ($max_queue / $buffer_capacity) * 100}")
  print_metric "Peak queue utilization:" "${queue_pct}%"
fi

# ─── 7. Capacity Limits ─────────────────────────────────────────────

header "7. Capacity Limits"

# Theoretical max: 4 partitions × 2 flushes/s × 200 batch × 5 drains = 8000 evt/s
theoretical_max=8000

# Measured sustained = max of generated rate during the window
measured_sustained=$(query_prometheus "max_over_time(rate(pipeline_events_generated_total[1m])[${R}:])")

print_metric "Theoretical max throughput:" "${theoretical_max} evt/s"
print_metric "Measured sustained rate:" "$(fmt_num "$measured_sustained") evt/s"

if [ -n "$measured_sustained" ] && [ "$measured_sustained" != "NaN" ]; then
  saturation=$(awk "BEGIN {printf \"%.1f\", ($measured_sustained / $theoretical_max) * 100}")
  headroom=$(awk "BEGIN {printf \"%.1f\", 100 - ($measured_sustained / $theoretical_max) * 100}")
  print_metric "Saturation:" "${saturation}%"
  print_metric "Headroom:" "${headroom}%"
fi

# 1M burst analysis
echo ""
echo -e "  ${BOLD}1M Burst Analysis:${NC}"
if [ -n "$measured_sustained" ] && [ "$measured_sustained" != "NaN" ]; then
  drain_time=$(awk "BEGIN {t = 1000000 / $measured_sustained; printf \"%.0f\", t}")
  print_metric "  Time to drain 1M events:" "~${drain_time}s ($(awk "BEGIN {printf \"%.1f\", $drain_time / 60}")min)"
  if [ -n "$max_queue" ] && [ "$max_queue" != "NaN" ]; then
    buffer_ok=$(awk "BEGIN {print ($max_queue < $buffer_capacity) ? \"YES\" : \"NO\"}")
    print_metric "  Buffer can absorb burst:" "$buffer_ok (peak ${max_queue:-0} / ${buffer_capacity})"
  fi
fi

# Bottleneck detection
echo ""
echo -e "  ${BOLD}Bottleneck Detection:${NC}"
stages=("gen_rate:Generation:$gen_rate" "proc_rate:Processing:$proc_rate" "pg_rate:Postgres:$pg_rate" "redis_pub_rate:Redis Pub:$redis_pub_rate")

min_stage=""
min_rate=""
for stage in "${stages[@]}"; do
  IFS=: read -r _ name rate <<< "$stage"
  if [ -n "$rate" ] && [ "$rate" != "NaN" ]; then
    if [ -z "$min_rate" ] || awk "BEGIN {exit !($rate < $min_rate)}" 2>/dev/null; then
      min_rate="$rate"
      min_stage="$name"
    fi
    print_metric "  ${name}:" "$(fmt_num "$rate") evt/s"
  fi
done

if [ -n "$min_stage" ]; then
  echo ""
  print_metric "  Likely bottleneck:" "$min_stage ($(fmt_num "$min_rate") evt/s)"
fi

# ─── Footer ──────────────────────────────────────────────────────────

echo ""
echo -e "${BOLD}═══════════════════════════════════════════════════════════════${NC}"
echo -e "  ${DIM}Report generated at $(date -u +"%Y-%m-%dT%H:%M:%SZ") | window=${R}${NC}"
echo -e "${BOLD}═══════════════════════════════════════════════════════════════${NC}"
echo ""
