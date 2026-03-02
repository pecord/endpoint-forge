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
    ramp: {
      executor: "ramping-vus",
      startVUs: 1,
      stages: [
        { duration: "30s", target: 10 },
        { duration: "1m", target: 30 },
        { duration: "30s", target: 30 },
        { duration: "1m", target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: [{ threshold: "rate<0.05", abortOnFail: false }], // allow some 429s
    summary_latency: ["p(95)<500"],
    alerts_latency: ["p(95)<500"],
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

  // Summary endpoint
  const summaryRes = http.get(
    `${BASE_URL}/api/v1/summary/${endpoint_id}`,
    authHeaders(data.analystToken)
  );

  if (summaryRes.status === 429) {
    rateLimited.add(1);
    check(summaryRes, {
      "rate-limited cleanly (429, no 5xx)": (r) => r.status === 429,
    });
  } else {
    summaryLatency.add(summaryRes.timings.duration);
    check(summaryRes, {
      "summary status ok": (r) => r.status === 200 || r.status === 404,
      "summary no 5xx": (r) => r.status < 500,
    });
  }
  errorRate.add(summaryRes.status >= 500);

  sleep(0.2);

  // Alerts endpoint
  const alertsRes = http.get(
    `${BASE_URL}/api/v1/alerts?min_score=30`,
    authHeaders(data.adminToken)
  );

  if (alertsRes.status === 429) {
    rateLimited.add(1);
    check(alertsRes, {
      "rate-limited cleanly (429, no 5xx)": (r) => r.status === 429,
    });
  } else {
    alertsLatency.add(alertsRes.timings.duration);
    check(alertsRes, {
      "alerts status ok": (r) => r.status === 200,
      "alerts no 5xx": (r) => r.status < 500,
    });
  }
  errorRate.add(alertsRes.status >= 500);

  sleep(0.2);
}
