# Observability Contract: Prometheus Metrics & Grafana Dashboard

**Scrape Endpoint**: `GET /actuator/prometheus` (Spring Boot Actuator + Micrometer Prometheus Registry)  
**Spec Trace**: `FR-022`, `FR-023`, `User Requirement: 面板数据包括用量通过Prometheus + Grafana`

## Exported Application Metrics

| Metric Name | Type | Labels | Description |
|-------------|------|--------|-------------|
| `ai_design_ai_calls_total` | Counter | `capability` (`STYLE_TRANSFER`, `TEXT_CREATIVE`, `DESIGN_ADVICE`), `status` (`SUCCESS`, `FAILED`) | Total AI capability invocations by outcome |
| `ai_design_ai_call_duration_seconds` | Timer (Histogram) | `capability`, `status` | External AI invocation duration distribution (p50/p95/p99) |
| `ai_design_credits_consumed_total` | Counter | `capability` | Net creator credits charged on successful AI calls |
| `ai_design_works_created_total` | Counter | `work_type` (`STYLE_IMAGE`, `WHITEBOARD_IMAGE`, `CREATIVE_TEXT`) | Total works created across studio, text workshop, and whiteboard |
| `ai_design_recharge_orders_total` | Counter | `status` (`CREATED`, `PAID`, `CANCELLED`) | Recharge order lifecycle counter |
| `ai_design_active_users_today` | Gauge | — | Current day distinct active creator count (`user_daily_activity` for `CURRENT_DATE`) |
| `ai_design_whiteboard_rooms_active` | Gauge | — | Current active in-memory collaborative whiteboard rooms |
| `ai_design_whiteboard_participants_active` | Gauge | — | Current connected WebSocket participants across all rooms |

## PromQL Queries Used in Grafana (`monitoring/grafana/dashboards/ai-design-overview.json`)

- **AI Total Calls (Range)**: `sum(increase(ai_design_ai_calls_total[24h]))`
- **AI Call Rate by Capability**: `sum by (capability) (rate(ai_design_ai_calls_total[5m]))`
- **AI Overall Success Rate (%)**:
  `100 * sum(ai_design_ai_calls_total{status="SUCCESS"}) / clamp_min(sum(ai_design_ai_calls_total), 1)`
- **AI P95 Latency by Capability (s)**:
  `histogram_quantile(0.95, sum by (le, capability) (rate(ai_design_ai_call_duration_seconds_bucket[5m])))`
- **Current Daily Active Users (DAU)**: `ai_design_active_users_today`
- **Credits Consumed Rate**: `sum by (capability) (increase(ai_design_credits_consumed_total[24h]))`
- **HTTP Request Rate & Error Rate**: Standard Spring Boot Micrometer `http_server_requests_seconds_*`

## Consistency Guarantee (`SC-007`)

- `ai_call_logs` in MySQL is the authoritative transactional source for `/api/admin/dashboard/metrics?range=today|7d|30d` (guaranteeing 0% discrepancy against database logs across arbitrary calendar windows).
- Micrometer counters/timers are emitted at the exact same commit point in `AiCallAuditService` so Prometheus + Grafana panels accurately reflect real-time usage, throughput, latency, and success-rate trends.
