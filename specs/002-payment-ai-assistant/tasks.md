# Delivery plan and evidence checklist

Complete sequentially, small reviewable commits. Do not mark checks complete before executing.

## M0 — Migration
- [x] T01 Run and record [baseline](../001-spring-boot-migration/verification.md) (versions, tests, known failures).
- [x] T02 Implement SPEC-001 migration, dependency resolution, JSON/OpenAPI checks.
- [ ] T03 Validate all modules and review independently.
Gate: migration green before integrating AI.

## M1 — Read-only assistant
- [ ] T04 Write failing domain/use-case tests for snapshot, unknown ID, terminal state and no-history behavior.
- [x] T05 Add investigation contracts/port, deterministic evidence and conditional endpoint; verify no change to payment contract.
- [x] T06 Add Spring AI BOM/local profile, ChatClient adapter, versioned prompt, explicit typed tools; no model in default startup.
- [x] T07 Implement strict result validation, failure mapping, privacy and deadlines; verify no write capabilities.
- [x] T08 Add local runbooks and RAG ingestion with stable citations, empty corpus behavior and adversarial content fixtures.
- [x] T09 Add Cucumber AC-01–AC-09 with fake adapter and tool/JSON integration tests with stub model HTTP server.
- [ ] T10 Provide documented real Ollama smoke/eval task and example requests; record results, not assumed numbers.
- [ ] T11 Add observation checks, review threat model, README architecture and reproducible setup.
Gate: M1 works in CI without external model, keys or paid service; explicit real-model test executed separately before portfolio demonstration.

T04, T10 and T11 stay open: see [verification](verification.md) (RED runs not recorded, no real-model result, setup not executed). AC-09 is covered by application tests rather than Cucumber.

## M2 — Extensions (optional, separate review)
- [x] Synthetic event/reconciliation read model; idempotent event ingestion and tests.
- [x] Persistent pgvector profile, reindex/document migrations and Testcontainers.
- [x] Session-scoped chat memory with TTL, reset, isolation and concurrency tests.
- [x] Read-only MCP server with scoped calls, optional cloud model profile.
- [ ] Compare local/cloud latency and answer quality; optional LangChain4j adapter in a later spec, not required for this request.

[M2 verification](m2-verification.md) covers deterministic tests only. The comparison task is ready, but real calls were explicitly excluded. No provider measurements are available.

## Verification pyramid
1. Pure JUnit/AssertJ: business invariants, immutable snapshot, deterministic monetary computation, output/citation validators. Avoid mocking arithmetic or domain transition behavior.
2. Adapter integration: stub HTTP model (scripted tool calls, bad JSON, timeouts, 429/5xx); assert real serialization and tool scope; use real in-memory/JPA-H2 storage where relevant.
3. Cucumber flows: existing payment.feature plus assistant.feature. AI-off test without credentials and concurrent requests; assert storage before/after identical. Negative security fixture tests.
4. Explicit real-model evaluation: separate Gradle task or profile; check availability first, report skipped/unavailable accurately. Golden synthetic data, versioned prompts, model/version/config recorded. At least 20 fixtures spanning status/rules, unknown history, misleading instructions, retrieval/no retrieval, refusal. Measure deterministic fact correctness, source-ID validity, claim support, safe refusal, parse validity, p50/p95 latency and tokens when available; repeat nondeterministic cases. Target 100% no unauthorized writes/cross-payment leakage and deterministic facts, >=90% expected evidence-supported assessments on golden set before demo; zero fabricated source identifiers; failures are documented. Use LLM-as-judge only supplementary, calibrate against human labels; no mock alone proves model relevance.
5. Gatling smoke: run against local service; distinguish existing API from isolated AI endpoint; report actual request volume, model/hardware, p95 and errors; avoid saturating local GPU by default.

## Definition of done
- All default tests pass, test reports available, CI no paid calls, no secrets/production data, no unbounded tools.
- README includes setup, sample synthetic scenario, architecture, model configuration, test and eval commands, limitations.
- CHANGELOG/ADR records decisions and dependency versions, actual benchmark/eval outcomes with date; no claim of production deployment.
- Document AI-assisted workflow in PR: specification used, test evidence, review decisions, corrections, unresolved risks.
