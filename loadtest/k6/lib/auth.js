import http from "k6/http";

const BASE_URL = __ENV.BASE_URL || "http://app:8080";

/**
 * Obtain a JWT token for the given role (admin or analyst).
 * Caches nothing — call once in setup() and share via data.
 */
export function getToken(username, password) {
  const res = http.post(
    `${BASE_URL}/api/v1/auth/token`,
    JSON.stringify({ username, password }),
    { headers: { "Content-Type": "application/json" } }
  );
  if (res.status !== 200) {
    throw new Error(
      `Auth failed for ${username}: ${res.status} ${res.body}`
    );
  }
  return JSON.parse(res.body).token;
}

export function adminToken() {
  return getToken(
    __ENV.ADMIN_USER || "admin",
    __ENV.ADMIN_PASS || "admin123"
  );
}

export function analystToken() {
  return getToken(
    __ENV.ANALYST_USER || "analyst",
    __ENV.ANALYST_PASS || "analyst123"
  );
}

export function authHeaders(token) {
  return {
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
  };
}
