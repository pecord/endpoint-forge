# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

This is a take-home coding assessment: build a simulated endpoint data pipeline and secure REST API for querying/analyzing collected security event data. Full spec in `spec.md`.

The project has four parts that build on each other:
1. **Data Collection Simulation** — Generate mock security events (process_start, file_access, network_connection), normalize timestamps, filter denylisted processes, output to flat file (JSONL/CSV)
2. **Data Storage** — Ingest into a relational DB (non-alert events, optimized for endpoint_id + timestamp queries) and a NoSQL store (alert events only, optimized for endpoint_id + alert_score lookups)
3. **REST API** — `GET /api/v1/summary/<endpoint_id>` (event stats from relational DB) and `GET /api/v1/alerts` (filtered alerts from NoSQL store, supports `endpoint_id` and `min_score` params)
4. **API Security** — JWT or API key auth with role-based access: `analyst` can access summary, `admin` can access both summary and alerts

## Key Domain Details

- Security events include: timestamp (ISO 8601), endpoint_id (UUID), event_type, user_id, process_name
- 1-5% of events are alerts with additional `alert_score` (1-100) and `alert_reason` fields
- Denylisted processes to filter: `system_idle_process`, `svchost.exe`
- Normalization adds `is_alert` boolean based on presence of `alert_score`
- Hardcoded `admin` key/token required for testing
