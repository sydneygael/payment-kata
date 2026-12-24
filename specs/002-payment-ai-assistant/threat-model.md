# SPEC-002 threat model review

Date: 2026-12-23. Scope: the local, single-user M1 assistant on synthetic data. Exposing it beyond localhost needs a new review.

| Threat | Control | Evidence | Residual risk |
|---|---|---|---|
| The model changes a payment | Only two tools exist, both read-only and without arguments; the use case only depends on `ReadPayment` | `assistant.feature` compares stored payments before and after; unknown `refundPayment` tool is rejected | None identified in the current tool set |
| Disclosure of another payment | The snapshot is bound before inference; tools take no identifier; foreign UUIDs in the answer are rejected | Validator tests, parallel Cucumber scenario | Identifiers written in another format are not detected |
| Prompt injection through the question or a runbook | Both are treated as data; only bundled runbooks are loaded; citations must match retrieved sources | Adversarial runbook and prompt scenarios, golden fixtures | The model can still write misleading free text |
| The answer claims that an action was performed | Deterministic English phrase detector on summary, hypotheses and checks | `ModelAnswerValidatorTest` | Heuristic: other languages and rephrasing bypass it, and some legitimate sentences are rejected |
| Fabricated facts, status or amounts | Facts are assembled in Java from the snapshot | Use-case and controller tests | The free-text summary can contradict the facts |
| Leakage through errors, logs or metrics | Generic error messages; only outcome, tool name, source IDs and timings are recorded | Controller tests | Prompt logging must stay disabled in any added configuration |
| Resource exhaustion | One deadline per request including the retry, concurrency limit, tool-call budget, output token limit, question and answer size limits | Adapter tests with a stub server | No rate limiting; a provider call ignoring interruption keeps its slot until it ends |
| Unauthenticated access | The `ai-ollama` profile listens on 127.0.0.1 only; the assistant is disabled by default | `application-ai-ollama.properties` | No authentication or payment-level authorization; a command-line override can expose it |
| Untrusted model or provider | Local Ollama by default; models are never pulled automatically | `pull-model-strategy=never` | A remote `OLLAMA_BASE_URL` would receive the question and payment snapshot |
| Actuator or H2 console exposure | Outside the assistant; unchanged from the base application | - | Must be checked before any non-local deployment |
