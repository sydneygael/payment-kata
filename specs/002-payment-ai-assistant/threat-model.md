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

## M2 local extension review (2026-12-24)

- Session keys combine the authenticated servlet principal (or one local bearer identity), payment ID and session UUID. There is no per-payment authorization in this demo. Possession of the shared local token means the same identity. Never use that mode for multiple users. Expiry is enforced on access, so idle data can remain in process memory until cleanup or shutdown.
- Prior questions and summaries can contain indirect prompt injections. Only validated turns are retained. The v2 prompt designates them as untrusted. They cannot change the payment binding, current facts, allowed tools or citation list. Free-text correctness still requires human review.
- Synthetic events come from local fixtures only. PostgreSQL holds source IDs, index revisions and vectors. A compromised index can affect ranking, but the application resolves returned content from the bundled corpus. Use the Compose database only for local demonstrations.
- The [MCP stdio transport](https://modelcontextprotocol.io/specification/2025-11-25/basic/transports) has no remote listener. A local client receives only the two argument-free [tools](https://modelcontextprotocol.io/specification/2025-11-25/server/tools) for the operator-selected payment. The separate localhost REST API still allows changes. Never give untrusted clients general HTTP or process access.
- Cloud use explicitly sends synthetic questions, conversation context, retrieved passages and snapshots to a third party. The local daemon account controls quota. Tests use an HTTP stub. Neither model behavior nor remote data handling has been evaluated.
