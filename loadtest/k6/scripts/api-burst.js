import http from "k6/http";
import { check, sleep } from "k6";
import { Rate, Trend, Counter } from "k6/metrics";
import { adminToken, analystToken, authHeaders } from "../lib/auth.js";

const BASE_URL = __ENV.BASE_URL || "http://app:8080";

const errorRate = new Rate("http_errors");
const summaryLatency = new Trend("summary_latency", true);
const alertsLatency = new Trend("alerts_latency", true);
const rateLimited = new Counter("rate_limited_429");

export const options = {
  scenarios: {
    burst: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "10s", target: 0 },    // quiet period
        { duration: "10s", target: 20 },   // sudden spike
        { duration: "30s", target: 20 },   // sustained burst
        { duration: "10s", target: 0 },    // drain
        { duration: "60s", target: 0 },    // recovery observation
      ],
    },
  },
  thresholds: {
    http_req_failed: [{ threshold: "rate<0.05", abortOnFail: false }],
    summary_latency: ["p(95)<1000"],   // relaxed for burst
    alerts_latency: ["p(95)<1000"],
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

  // Hit both endpoints rapidly
  const summaryRes = http.get(
    `${BASE_URL}/api/v1/summary/${endpoint_id}`,
    authHeaders(data.analystToken)
  );
  if (summaryRes.status === 429) {
    rateLimited.add(1);
  } else {
    summaryLatency.add(summaryRes.timings.duration);
  }
  check(summaryRes, {
    "no 5xx on summary": (r) => r.status < 500,
  });
  errorRate.add(summaryRes.status >= 500);

  const alertsRes = http.get(
    `${BASE_URL}/api/v1/alerts?endpoint_id=${endpoint_id}&min_score=10`,
    authHeaders(data.adminToken)
  );
  if (alertsRes.status === 429) {
    rateLimited.add(1);
  } else {
    alertsLatency.add(alertsRes.timings.duration);
  }
  check(alertsRes, {
    "no 5xx on alerts": (r) => r.status < 500,
  });
  errorRate.add(alertsRes.status >= 500);

  sleep(0.1);
}
