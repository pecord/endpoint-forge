import http from "k6/http";
import { check, sleep } from "k6";
import { Rate, Trend, Counter } from "k6/metrics";
import { adminToken, analystToken, authHeaders } from "../lib/auth.js";

const BASE_URL = __ENV.BASE_URL || "http://app:8080";

// Custom metrics
const summaryLatency = new Trend("summary_latency", true);
const alertsLatency = new Trend("alerts_latency", true);
const rateLimited = new Counter("rate_limited_429");
const serverErrors = new Counter("server_errors_5xx");
const errorRate = new Rate("http_errors");

export const options = {
  scenarios: {
    capacity: {
      executor: "ramping-arrival-rate",
      startRate: 5,
      timeUnit: "1s",
      preAllocatedVUs: 50,
      maxVUs: 300,
      stages: [
        // Phase 1: Warmup
        { duration: "30s", target: 5 },
        // Phase 2: Progressive ramp
        { duration: "30s", target: 10 },
        { duration: "1m", target: 25 },
        { duration: "1m", target: 50 },
        { duration: "1m", target: 100 },
        { duration: "1m", target: 200 },
        // Phase 3: Sustained peak
        { duration: "2m", target: 150 },
      ],
    },
  },
  thresholds: {
    http_req_failed: [{ threshold: "rate<0.10", abortOnFail: false }],
    summary_latency: ["p(95)<2000"],
    alerts_latency: ["p(95)<2000"],
  },
};

export function setup() {
  let ready = false;
  for (let i = 0; i < 30; i++) {
    try {
      const res = http.get(`${BASE_URL}/actuator/health`);
      if (res.status === 200) {
        ready = true;
        break;
      }
    } catch (_) {
      // ignore
    }
    sleep(2);
  }
  if (!ready) {
    throw new Error("App not ready after 60s");
  }

  return {
    adminToken: adminToken(),
    analystToken: analystToken(),
  };
}

export default function (data) {
  const endpoint_id = "00000000-0000-0000-0000-000000000001";

  // 60/40 split: summary vs alerts
  if (Math.random() < 0.6) {
    // Summary endpoint (analyst role)
    const res = http.get(
      `${BASE_URL}/api/v1/summary/${endpoint_id}`,
      authHeaders(data.analystToken)
    );

    if (res.status === 429) {
      rateLimited.add(1);
    } else {
      summaryLatency.add(res.timings.duration);
    }

    if (res.status >= 500) {
      serverErrors.add(1);
    }

    check(res, {
      "summary: no 5xx": (r) => r.status < 500,
    });
    errorRate.add(res.status >= 500);
  } else {
    // Alerts endpoint (admin role)
    const minScore = Math.floor(Math.random() * 80) + 10;
    const res = http.get(
      `${BASE_URL}/api/v1/alerts?endpoint_id=${endpoint_id}&min_score=${minScore}`,
      authHeaders(data.adminToken)
    );

    if (res.status === 429) {
      rateLimited.add(1);
    } else {
      alertsLatency.add(res.timings.duration);
    }

    if (res.status >= 500) {
      serverErrors.add(1);
    }

    check(res, {
      "alerts: no 5xx": (r) => r.status < 500,
    });
    errorRate.add(res.status >= 500);
  }
}
