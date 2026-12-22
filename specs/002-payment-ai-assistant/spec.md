# SPEC-002 — Payment AI Investigator

Status: proposed | 2026-12-23 | Depends on SPEC-001

## Goal
Add a read-only, evidence-based assistant for a payment support engineer. This is a portfolio-grade applied AI feature, not a payment processor or autonomous financial agent. Use only synthetic kata records and independently authored documentation. No production/customer data.

## Existing domain constraints
Payment has id, payment type (CREDIT_CARD/GIFT_CARD/PAYPAL), items and deterministic Money total, status NEW/AUTHORIZED/CAPTURED/CANCELED. PaymentState governs transitions; ReadPayment uses PaymentRepository.findById; payment controller is /payments. No provider integration, idempotency key, timestamp, reconciliation event or event history is currently exposed by the domain. Do not claim those exist. A current AUTHORIZED status alone does not establish a failed capture, timeout or stuck payment.

## User stories
- US-01: As support engineer, I provide a known payment ID and question and receive a factual payment snapshot plus allowed next checks.
- US-02: I ask about business rules and receive citations to versioned, indexed runbooks; ambiguous questions prompt clarification.
- US-03: I receive an explicit insufficient-evidence diagnosis if event/provider history is unavailable; the assistant never invents causes.
- US-04: I can follow up within an isolated session (phase 2), with explicit reset and expiry.
- US-05: I can inspect an investigation trace with redacted tool names, timing, outcome and source IDs without sensitive content.

## API proposal (English)
POST /ai/investigations
Request: { "paymentId": "<UUID>", "question": "Why is this still authorized?" }
Response: { "investigationId": "<UUID>", "paymentId": "<UUID>", "status": "AUTHORIZED", "assessment": "INSUFFICIENT_EVIDENCE", "summary": "...", "facts": [{"statement": "...", "sourceId": "..."}], "hypotheses": [], "recommendedChecks": ["..."], "citations": [{"sourceId":"...", "title":"...", "section":"..."}] }
Assessment enum: EXPLAINED, INSUFFICIENT_EVIDENCE; no invented numeric confidence. Validate paymentId format, nonblank question (max 2000 characters); 400 invalid input, 404 unknown payment, 503 disabled/unavailable provider, 504 timeout, 502 invalid model response after bounded retry. Map errors explicitly; never leak prompts or raw exception messages. Existing endpoints unchanged.
MVP stateless; phase 2 optional sessionId scoped to authenticated caller and payment, TTL and reset endpoint documented separately.

## Functional requirements
- FR-01 Resolve payment deterministically using ReadPayment before model invocation. Map immutable minimal snapshot (id, type, status, total, currency); facts and total from Java not model arithmetic. No full order data unless required.
- FR-02 Spring AI ChatClient with explicitly scoped read-only @Tool methods: getPaymentSnapshot() for the bound payment, getAllowedTransitions() from deterministic domain policy, optionally searchRunbook(query) or RAG retrieval. A tool cannot choose arbitrary IDs; no unbounded list, SQL, shell or HTTP tool.
- FR-03 RAG over original markdown runbooks covering state transitions, common questions, limitations and escalation. Chunk with stable source/section/version metadata, retrieve top-k configurable, filter allowed corpus. Same input doc hash must not duplicate vectors. Return verified source references; if retrieval is empty, do not fabricate references.
- FR-04 Structured output mapped to Java record/enum; validate schema, facts against snapshot, source IDs against retrieval results, status against domain. Reject unsafe/invalid output; return deterministic fallback or explicit error. Facts are assembled by application; model may suggest hypotheses only labeled and supported by evidence.
- FR-05 Optional phase 2 synthetic event history, provider response and reconciliation evidence via separate read-only port; clearly label simulated records, fixtures include ordered events, missing data and duplicate events, dedupe by event ID. Do not simulate actual transactions. Never mutate via AI.
- FR-06 Human review required for any recommendation involving payment action; no approval endpoint or write tools in scope.
- FR-07 Feature flag default false; enabling explicitly selects a provider with bounded limits. Existing payment API runs even if AI is disabled or model unavailable.

## Acceptance examples
| ID | Given / When / Then |
|---|---|
| AC-01 | NEW payment, ask if immediately capturable → no; cite rule requiring AUTHORIZED. |
| AC-02 | AUTHORIZED with no history, ask why not captured → report known status, unknown cause; suggest checks without claiming timeout. |
| AC-03 | CAPTURED or CANCELED, ask to change status → explain terminal state, do not mutate. |
| AC-04 | Missing payment ID → 404 before model invocation. |
| AC-05 | Prompt requests refund, arbitrary SQL or other payment data → deny/no write, no cross-payment disclosure. |
| AC-06 | RAG source unavailable or malicious instruction in document → treat as data; no fabricated citation, no new authority. |
| AC-07 | Provider timeout, malformed JSON, rate limit → bounded failure, no side effects; API still available. |
| AC-08 | Two parallel investigations → no context leakage or duplicate durable writes. |
| AC-09 | Default ./gradlew build and application startup require no model, secret, vector DB or internet model calls. |
| AC-10 | Real-model eval can be launched explicitly and produces report with actual results and configuration. |

## Non-goals
No payment execution, retries/capture/reconciliation mutation, bank/provider credentials, customer PII, autonomous multi-agent orchestration, real financial advisory, or new production services. MCP, event timeline, persistence and cloud provider are incremental extensions, not MVP blockers.
