import http from "k6/http";
import { check, sleep } from "k6";
import { Rate, Trend } from "k6/metrics";
import { adminToken, analystToken, authHeaders } from "../lib/auth.js";

const BASE_URL = __ENV.BASE_URL || "http://app:8080";

// Custom metrics
const errorRate = new Rate("http_errors");
const summaryLatency = new Trend("summary_latency", true);
const alertsLatency = new Trend("alerts_latency", true);

export const options = {
  scenarios: {
    steady: {
      executor: "constant-vus",
      vus: 2,
      duration: "3m",
    },
  },
  thresholds: {
    http_req_failed: [{ threshold: "rate<0.001", abortOnFail: false }], // <0.1% 5xx
    summary_latency: ["p(95)<500"],   // p95 < 500ms
    alerts_latency: ["p(95)<500"],    // p95 < 500ms
    http_errors: ["rate<0.001"],
  },
};

export function setup() {
  // Wait for the app to be fully ready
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

  // GET /api/v1/summary/<endpoint_id> — analyst role
  const summaryRes = http.get(
    `${BASE_URL}/api/v1/summary/${endpoint_id}`,
    authHeaders(data.analystToken)
  );
  summaryLatency.add(summaryRes.timings.duration);
  const summaryOk = check(summaryRes, {
    "summary status 200 or 404": (r) => r.status === 200 || r.status === 404,
    "summary no 5xx": (r) => r.status < 500,
  });
  errorRate.add(!summaryOk);

  sleep(0.5);

  // GET /api/v1/alerts — admin role
  const alertsRes = http.get(
    `${BASE_URL}/api/v1/alerts?min_score=50`,
    authHeaders(data.adminToken)
  );
  alertsLatency.add(alertsRes.timings.duration);
  const alertsOk = check(alertsRes, {
    "alerts status 200": (r) => r.status === 200,
    "alerts no 5xx": (r) => r.status < 500,
  });
  errorRate.add(!alertsOk);

  sleep(0.5);
}
