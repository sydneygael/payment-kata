# Exercise OnePay - Version 2.1

## Objective

Create a Spring Boot application exposing a RESTful API to manage _payments_.
This API must allow creating, reading, and modifying _payments_ in an H2 database.

A _payment_ confirms the purchase order of one or more _items_, and consists of:

- An object `Transaction` with the following required attributes:
  - Total amount of the transaction, in Euros.
  - Payment type, one of the following: `CREDIT_CARD`, `GIFT_CARD`, `PAYPAL`.
  - Payment status, one of the following: `NEW`, `AUTHORIZED`, `CAPTURED`, `CANCELED`.
  - One or more `Item` objects, each having the following required attributes:
    - Item name.
    - Price.
    - Quantity.

### Business rules

- A newly created `Transaction` must be in the status `NEW`.
- It is only possible to change the transaction status to `CAPTURED` when the transaction is currently in status `AUTHORIZED`.
- It is not possible to change the status of a `CAPTURED` or `CANCELED` transaction.
- It is not possible to change the purchase order when the transaction is modified.

## Validation

To verify the correctness of the API, build a test suite representing the following scenario:

- Creation of a `Transaction` with payment type `CREDIT_CARD`, for an order of **5** T-shirts costing **19.99** Euros each.
- Modification of the transaction to the status `AUTHORIZED`.
- Modification of the transaction to the status `CAPTURED`.

- Creation of a `Transaction` with payment type `PAYPAL`, for an order of **1** bike costing **208.00** Euros and **1** pair of shoes costing **30.00** Euros.
- Modification of the transaction to the status `CANCELED`.

- Retrieval of all transactions.

## Build and run

| Component | Version |
| --- | --- |
| Java / Gradle wrapper | 25 / 9.3.1 |
| Spring Boot plugin and BOM | 4.2.1 |
| Spring MVC / Spring Batch | 7.1.1 / 6.1.1 |
| Jackson Databind (application and acceptance tests) | 3.1.9 |
| springdoc Web MVC UI and API | 3.3.0 |
| H2 | 2.5.252 |
| Cucumber / Gatling | 7.30.0 / 3.11.4 |

Set `JAVA_HOME` to a JDK 25 installation. From the repository root, run the following commands in a POSIX shell.

```sh
chmod +x gradlew
./gradlew clean build
java -jar infrastructure/build/libs/payment.jar --server.address=127.0.0.1
```

In PowerShell, replace `./gradlew` with `& "$env:JAVA_HOME/bin/java.exe" -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain`.

The default server uses virtual threads and an in-memory payment repository. To use JPA with the embedded H2 database, add `--app.payment.storage.type=jpa` to the Java command. Both modes lose data on shutdown. Neither requires an external database, model or API key. The optional PostgreSQL index stores runbook embeddings only.

Check [health](http://127.0.0.1:9090/actuator/health), [OpenAPI](http://127.0.0.1:9090/v3/api-docs) and [Swagger UI](http://127.0.0.1:9090/swagger-ui/index.html).

Open the [technical guide in French](http://127.0.0.1:9090/docs/index.html) directly or follow **Technical guide (FR)** in Swagger UI. The API serves it without a separate frontend build.

For a separate local smoke test, start a fresh default server and run `./gradlew :perf-test:gatling` in another terminal. It sends 10 creates and 10 list requests per second for one minute to localhost:9090. Check the failed request count in `perf-test/build/gatling-results/<run>/index.html`. This simulation runs separately from CI.

See the [SPEC-001 verification record](specs/001-spring-boot-migration/verification.md) for before/after results and rollback.

## Payment AI investigator (SPEC-002)

A read-only assistant that explains the state of a synthetic payment from verified evidence. It is disabled by default: `POST /ai/investigations` then answers 503, and the payment API is unaffected.

```mermaid
flowchart LR
  C[InvestigationController] --> U[InvestigatePayment]
  U --> R[ReadPayment]
  U --> S[RunbookSearch]
  U --> M[InvestigationModel]
  M --> A[Spring AI ChatClient] --> O[Local Ollama]
  A --> T[Two read-only tools bound to the payment]
  U --> V[ModelAnswerValidator]
```

The domain (plain Java) computes status, total and allowed transitions, and validates the model answer. Spring AI 2.1.1, the prompt (`prompts/investigation-system-v2.st`) and the runbooks (`runbooks/*.md`) live in `infrastructure`.

### Run it locally

Install [Ollama](https://ollama.com), pull a tool-capable model, then start the application with the `ai-ollama` profile, which listens on 127.0.0.1 only.

```sh
ollama pull qwen3:8b
./gradlew build
java -jar infrastructure/build/libs/payment.jar --spring.profiles.active=ai-ollama
```

Create a synthetic payment, then investigate it with the returned `id`.

```sh
curl -X POST http://127.0.0.1:9090/payments -H 'Content-Type: application/json' \
  -d '{"paymentType":"CREDIT_CARD","paymentStatus":"NEW","items":[{"name":"T-shirt","price":19.99,"quantity":5}]}'
curl -X POST http://127.0.0.1:9090/ai/investigations -H 'Content-Type: application/json' \
  -d '{"paymentId":"<id>","question":"Is this payment immediately capturable?"}'
```

The response contains `investigationId`, `paymentId`, `status`, `assessment` (`EXPLAINED` or `INSUFFICIENT_EVIDENCE`), `summary`, `facts`, `hypotheses`, `recommendedChecks` and `citations`. Errors: 400 invalid request, 404 unknown payment, 502 invalid model answer after one retry, 503 disabled, busy or unavailable provider, 504 timeout.

### Configuration

| Property | Default in `ai-ollama` |
| --- | --- |
| `OLLAMA_BASE_URL` | `http://127.0.0.1:11434` |
| `OLLAMA_CHAT_MODEL` | `qwen3:8b` |
| `OLLAMA_EMBEDDING_MODEL` (vector mode only) | `nomic-embed-text` |
| `app.ai.request-timeout` (whole request, retry included) | `20s` |
| `app.ai.max-concurrency` | `2` |
| `app.ai.max-tool-calls` | `5` |
| `app.ai.rag.mode` | `lexical` (`vector` uses an in-memory store, indexed at startup) |
| `app.ai.rag.top-k` | `4` |

The default model expects a GPU with enough memory. On smaller hardware, set `OLLAMA_CHAT_MODEL` to a smaller tool-capable model such as `qwen3:4b` and raise `app.ai.request-timeout`.

Metrics: `payment.ai.investigations` (by outcome), `payment.ai.tool.calls` (by tool) and the Spring AI `gen_ai.client.*` meters.

With the application running under the `ai-ollama` profile, `./gradlew :perf-test:gatlingAi` sends five sequential investigations.

### Test and evaluate

`./gradlew test` needs no model, key or network access: adapter tests use a stub HTTP server and `assistant.feature` uses a scripted model. The real-model evaluation is opt-in:

```sh
./gradlew :infrastructure:aiEval
```

It runs the 22 golden fixtures (`eval/golden-fixtures-v1.json`), three times each unless `AI_EVAL_REPEATS` says otherwise, and writes `infrastructure/build/reports/ai-eval/report.md`. It is reported as skipped when Ollama or the model is unavailable. No real-model result has been recorded yet.

### Safety and limitations

- The only tools take no argument and read the payment bound to the request. There is no write, SQL, shell or HTTP tool.
- Questions and runbook passages are untrusted data. Unknown citations, unsupported hypotheses, foreign payment identifiers and oversized answers are rejected.
- Error messages are generic. Logs and metrics (`payment.ai.investigations`) carry no question, answer or payment identifier.
- English text claiming that a payment action was performed or will be performed is rejected. This is a heuristic: other languages or phrasings can pass, and some legitimate sentences can be rejected.
- The validator does not otherwise check the meaning of the model's free text: a wrong summary with valid citations would pass. Human review is required before any payment action.
- Stateless requests and the payment API have no authentication. Keep the application on localhost with synthetic data.
- The payment domain has no currency or real provider history.

### Optional M2 extensions

**Simulated evidence.** With `ai-ollama`, add `--app.payment.storage.type=jpa --app.ai.synthetic-payment-id=1`. Create the first payment on a fresh instance, then investigate ID `1`. The read-only history port supplies two ordered, explicitly simulated facts (provider ACCEPTED, reconciliation PENDING). Other IDs retain unknown history. Java still computes the current state from the payment.

**Follow-ups.** Set `AI_SESSION_TOKEN` to a private, random value of at least 32 characters before startup for one local operator. Send `Authorization: Bearer <token>` and add a client-generated UUID field `sessionId` to the investigation body. Use the same credentials for `DELETE /ai/investigations/sessions/{sessionId}?paymentId=1` (204). Without authentication, session requests return 401. A servlet principal takes precedence when provided by a trusted container. Never share the local token between users.

The controller keeps three validated question/summary pairs per caller, session and payment in memory. An omitted session ID keeps the request stateless. Entries expire after 15 minutes of inactivity and are removed on the next session access. Busy sessions or a full 256-session store return 503. Reset detaches any in-flight result. The prompt treats earlier turns as untrusted context.

**Persistent runbooks.** Set `RUNBOOK_DB_PASSWORD` locally and use Docker Compose with a dedicated database.

```sh
docker compose -f compose.pgvector.yml up -d --wait
ollama pull nomic-embed-text
java -jar infrastructure/build/libs/payment.jar --spring.profiles.active=ai-ollama,ai-pgvector --app.ai.rag.reindex=true
```

Omit the reindex flag on subsequent starts. The bootstrap applies `pgvector/V1__runbooks.sql` and atomically replaces the small index after embedding the bundled documents. Bump the Markdown version when editing a runbook. Reindex after changes to text, sections, model, weights or dimension. The variable-length vector column accepts the model's dimensions. A mismatched corpus/model revision yields no citations. Search resolves IDs against bundled content and requires cosine similarity of at least 0.65. Keep the named volume when stopping Compose. Run `./gradlew :infrastructure:pgvectorTest` with Docker for the isolated integration test.

**MCP over stdio.** Launch `MCP_PAYMENT_ID=1 java -jar infrastructure/build/libs/payment.jar --mcp-stdio` from a local MCP client. The process also starts the existing payment REST API on loopback with fresh JPA/H2 storage. Create the synthetic payment there using the example above. The MCP connection exposes only `getPaymentSnapshot` and `getAllowedTransitions`, without arguments, for the configured payment (20 reads per process). There is no HTTP MCP transport. The local REST API remains writable independently of MCP.

**Cloud and comparison.** The optional `ai-cloud` profile uses a signed-in local [Ollama gateway](https://docs.ollama.com/cloud). Set `OLLAMA_CLOUD_MODEL` to a tool-capable cloud model installed in that daemon. Cloud inference sends synthetic context to Ollama and can consume quota. Native structured output is disabled for this profile. Java validates the returned JSON. Only with explicit opt-in, run `./gradlew :infrastructure:aiCompare` to compare `OLLAMA_CHAT_MODEL` and `OLLAMA_CLOUD_MODEL` through the default loopback daemon. Check `infrastructure/build/reports/ai-eval/comparison.md` for p50/p95, assessment, citation support, failures and safety metrics. These checks do not prove semantic correctness. No real-model comparison has been executed for M2.

See the [SPEC-002 verification record](specs/002-payment-ai-assistant/verification.md) and [threat model review](specs/002-payment-ai-assistant/threat-model.md).

## Submission

The API must be built in English.

The code must be delivered as a project accessible via a public Git repository (Github, Gitlab, or similar). If this is not possible, please contact us in advance.

Feel free to ask us any questions or clarifications about the exercise.
