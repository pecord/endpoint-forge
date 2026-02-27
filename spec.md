# Senior Software Engineer Take-Home Coding Assessment

This assessment is designed to evaluate your capabilities across several core areas essential to our work in endpoint data collection and security. We are looking for candidates who can demonstrate proficiency in data collection, processing, storage, analysis, and API security.

The assessment is divided into four parts, each building upon the previous one. We recommend allocating a maximum of **6-8 hours** for this entire assessment. Please use a language of your choice and deliver your solution in a git repository. You are encouraged to use AI to complete this task.

---

## Goal

The overarching goal is to build a simulated endpoint data pipeline and a secure API service to query and analyze the collected data.

---

## Part 1: Endpoint Data Collection Simulation and Initial Processing

### Objective

Simulate the collection of security-relevant data from an "endpoint" and perform initial data cleaning and normalization.

### Requirements

1. **Data Simulation:** Create a script or application that continuously generates mock security event data. This data should include, but not be limited to:
   - `timestamp` (ISO 8601 format)
   - `endpoint_id` (UUID or unique string identifier for the source machine)
   - `event_type` (e.g., `"process_start"`, `"file_access"`, `"network_connection"`)
   - `user_id` (mock user ID)
   - `process_name` (e.g., `"cmd.exe"`, `"powershell.exe"`, `"chrome.exe"`)
   - **Simulated Security Alert:** Include a small percentage (e.g., 1-5%) of events that represent a security alert. These "alert" events must include an additional field, `alert_score` (integer 1-100), and a descriptive `alert_reason`.

2. **Normalization and Filtering:** Implement a processing function that takes the raw simulated data and performs the following:
   - Ensure all timestamps are uniform and valid.
   - Filter out events where `process_name` is on a simple static denylist (e.g., `"system_idle_process"`, `"svchost.exe"`).
   - Add a new field, `is_alert` (boolean), based on the presence of the `alert_score` field.

3. **Output:** The normalized data should be temporarily stored in a simple, flat-file structure (e.g., a line-delimited JSON file or CSV) for use in Part 2.

---

## Part 2: Data Storage and Persistence

### Objective

Load the processed data from Part 1 into two distinct data stores to demonstrate familiarity with varied storage technologies.

### Requirements

1. **Relational Store (PostgreSQL / SQLite / MySQL):**
   - Design a schema to store the normalized, non-alert events (the majority of the data).
   - Write a script to ingest the flat-file output from Part 1 into this relational database.
   - Ensure the schema is optimized for querying by `endpoint_id` and `timestamp`.

2. **NoSQL Store (MongoDB / Redis / DynamoDB):**
   - SQLite can be used as the relational store, but use a second technology for the NoSQL store (e.g., a second SQLite instance with a different structure if necessary, but preference is for a true NoSQL store if time permits).
   - Design a separate structure to store only the high-value security alert events.
   - Write a script to ingest only the alert events (`is_alert: true`) into this NoSQL store.
   - The NoSQL structure should prioritize fast lookups of alerts by `endpoint_id` and quick retrieval of the `alert_score`.

---

## Part 3: Data Analysis and API Development

### Objective

Develop a RESTful API service to allow external systems to query and analyze the data stored in Part 2.

### Requirements

1. **API Framework:** Use a standard web framework to create the API.

2. **Endpoint 1: Event Summary** — `GET /api/v1/summary/<endpoint_id>`
   - Accepts an `endpoint_id`.
   - Queries the Relational Store (Part 2) and returns a summary object for that endpoint, including:
     - Total number of collected events.
     - Most frequent `process_name`.
     - A breakdown of event counts by `event_type`.

3. **Endpoint 2: Alert Retrieval** — `GET /api/v1/alerts`
   - Accepts optional query parameters: `endpoint_id`, `min_score`.
   - Queries the NoSQL Store (Part 2).
   - Returns a list of all alerts, filtered by the provided parameters. If no parameters are provided, return the 10 most recent alerts.

4. **Error Handling:** Implement robust error handling (e.g., `404` for missing endpoint, `400` for bad input).

---

## Part 4: API Security Implementation

### Objective

Secure the API endpoints developed in Part 3 using a common authentication and authorization mechanism.

### Requirements

1. **Authentication:** Implement a simple API Key or JSON Web Token (JWT) based authentication mechanism.
   - The service must have a hardcoded `"admin"` key/token for testing purposes.
   - All API endpoints from Part 3 must require a valid key/token in the request header (e.g., `Authorization: Bearer <token>` or `X-API-Key: <key>`).

2. **Authorization (Role-Based Simulation):**
   - Simulate two roles: `analyst` and `admin`.
   - `GET /api/v1/summary/<endpoint_id>` is accessible by both `analyst` and `admin`.
   - `GET /api/v1/alerts` is restricted to the `admin` role only. You must be able to demonstrate this restriction.

3. **Documentation:** Provide a brief explanation of how to generate the required token/key and how to test both authorized and unauthorized access scenarios.

---

## Submission Guidelines

Please submit your solution as a single git repository containing:

1. **Source Code:** All necessary code to run the application (Parts 1-4).
2. **Setup Instructions:** A `README.md` file with clear, concise instructions on how to set up the environment, run the data collection/ingestion scripts, and start the API service. Include clear examples of how to query the secured API endpoints.
3. **Design Notes** *(Optional but Recommended):* A brief section in the README outlining any trade-offs or design decisions you made regarding schema, technology choice, or security implementation.