# Changelog

## Unreleased

### Added
- SPEC-002 M2 (2026-12-24) adds synthetic history, expiring authenticated sessions, prompt v2, local stdio MCP and an optional Ollama Cloud profile. The opt-in `:infrastructure:aiCompare` report uses the same golden fixtures on both profiles. No real inference, quality or latency measurements were authorized for this delivery.
- A separate pgvector database uses the Boot 4.2.1 BOM versions of PostgreSQL JDBC (42.7.15) and Testcontainers (2.0.5). The index uses `pgvector/pgvector:pg16`. See [M2 evidence](specs/002-payment-ai-assistant/m2-verification.md).
- SPEC-002 M1: read-only payment AI investigator (`POST /ai/investigations`), disabled by default.
- Spring AI 2.1.1 with a local Ollama adapter, two read-only tools and versioned runbooks with citations.
- Opt-in real-model evaluation (`:infrastructure:aiEval`) and load smoke (`:perf-test:gatlingAi`).
- Tool-call metric `payment.ai.tool.calls`, explicit runbook indexing in vector mode, threat model review.

### Fixed
- The retry after an invalid model answer now shares the request deadline instead of starting a new one.
- Unreadable model output is now retried once, like an answer rejected by validation.
- English model text claiming that a payment action was performed is now rejected.

### Decisions
- Facts, status, total and transitions are computed in Java; the model only contributes checked free text.
- Lexical retrieval is the default because it needs no model; vector retrieval is optional.
- Spring AI retries are disabled; the use case owns the single bounded retry.
- The action-claim guard is a heuristic: it does not prove that free text is correct.

## 2026-12-23

### Changed
- SPEC-001: migration to Spring Boot 4.2.1 on Java 25.
