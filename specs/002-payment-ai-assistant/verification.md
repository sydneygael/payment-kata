# SPEC-002 M1 verification record

Date: 2026-12-23. Branch: `feature/spec-002-payment-ai-assistant`, from `main` (effe13b). JDK: Temurin 25.0.3. Gradle 9.3.1. Result: **REPLAN for the M1 gate** (real-model evaluation and full packaging build are missing); deterministic criteria are met.

## Plan

- Scope: M1 (T04–T11), AC-01–AC-10. M2 extensions are out of scope.
- Risks: model output overriding business facts, prompt injection, cross-payment disclosure, default startup depending on a model.
- Baseline before changes (`gradlew build -x bootJar`): domain 13, infrastructure 15, validation-test 6 tests, no failure. `clean` was blocked by a locked `payment.jar`.

## Act

- Tests with an observed failure before the fix: outcome metric (`MeterNotFoundException`) and provider rate-limit mapping (`InvalidModelResponse` instead of `InvestigationUnavailable`).
- No failing run is recorded for the other increments, so the RED step required by AGENTS.md is not evidenced for them. Runbook search was implemented before its test was first run. The Cucumber scenarios and tool-budget tests were added after the behavior they cover.

## Evaluate

Command: `gradlew :domain:test --rerun :infrastructure:test --rerun :validation-test:test --rerun`

| Module | Tests | Failed | Skipped |
|---|---|---|---|
| domain | 27 | 0 | 0 |
| infrastructure | 40 | 0 | 0 |
| validation-test | 30 | 0 | 0 |

The 30 acceptance executions are 15 scenarios, each run by both the Cucumber engine and `ValidationRunner`.

| Criteria | Evidence |
|---|---|
| AC-01–AC-08 | `assistant.feature` with a scripted model; stored payments compared before and after |
| AC-05–AC-07 adapter behavior | `SpringAiInvestigationModelTest` against a stub Ollama HTTP server |
| AC-09 | `PaymentApplicationTest.keepsAiDisabledByDefaultAndPaymentApiAvailable`, in-memory and JPA |
| AC-10 | `gradlew :infrastructure:aiEval` launched once: **SKIPPED, Ollama unreachable, no metric measured** |

## Decisions

- Spring AI BOM 2.1.1 with `spring-ai-starter-model-ollama` and `spring-ai-vector-store`.
- Lexical retrieval is the default because it needs no model; vector retrieval is optional.
- Spring AI retries are disabled; the use case retries an invalid answer once.
- The snapshot has no currency because the domain `Money` type has none.

## Not verified and known deviations

- `gradlew clean build` was not run (declined during the session), so `bootJar`, the Docker image and the README `java -jar` steps are unverified with the new dependencies.
- No real model has been called: tool support, structured output, citation support, injection resistance, latency and tokens of `qwen3:8b` are unknown. The executed path of the evaluation test has never run. The prompt is `investigation-system-v1`.
- Vector mode is tested with a fake embedding model only.
- The retry after an invalid answer gets a new deadline (up to 40 s in total), whereas the architecture asks for the remaining deadline.
- Spring AI's own model and token metrics are not asserted by tests. Tool calls are logged but not counted as a metric.
- Vector mode indexes the runbooks on the first search rather than in an explicit bootstrap step.
- No Gatling smoke run for the AI endpoint. No independent review yet.
