# SPEC-002 M2 verification

2026-12-24 · Windows · Temurin 25.0.3 · Gradle 9.3.1 · Boot 4.2.1 · Spring AI 2.1.1

## Plan

Cover FR-05 and US-04, maintain AC-01 through AC-09, and extend AC-10 with an explicit local/cloud comparison. Keep the payment API intact, scope every read, prevent stale evidence, and keep inference and Docker out of default tests. The requested verification scope excludes real inference. This record supplements the historical M1 results.

## Act

The original PowerShell wrapper invocation of `clean build` failed before tests because the existing payment.jar was locked. The running process was left alone. An init script isolated all generated outputs. The baseline used `m2.init.gradle` and `build-m2` instead of the paths below. It passed 64 domain, 48 infrastructure and 30 acceptance executions with no failures or skips.

```powershell
$env:JAVA_HOME='C:/Users/sydne/.jdks/temurin-25.0.3'
# Contents of the temporary build/m2.init.gradle used for verification
# beforeProject { p -> p.layout.buildDirectory.set(p.file("build/m2")) }
& "$env:JAVA_HOME/bin/java.exe" -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --console=plain --project-cache-dir "$env:TEMP/payment-m2" -I build/m2.init.gradle clean build :infrastructure:pgvectorTest --continue
```

Focused Gradle runs used the same wrapper. After fixing duration conversion in the test context, `:infrastructure:test --tests '*ExtensionsTest'` failed on missing simulated facts and absent pgvector wiring. The fixture reader now deduplicates out-of-order events and filters on the resolved payment. The dedicated JDBC adapter resolves IDs against bundled content. A subsequent `:infrastructure:pgvectorTest` showed that an orthogonal query returned an unrelated passage. The cosine cutoff fixed that failure. Repeated indexing, a new reader, a model revision mismatch and document removal were exercised on real PostgreSQL with deterministic embeddings.

`:infrastructure:test --tests '*ExtensionsTest.synthetic*' --tests '*InvestigationControllerTest.sessions*'` passed the history case and failed the session authentication case. The session store now isolates caller, payment and session, excludes concurrent turns on a single key and detaches in-flight results on reset. MockMvc, clock and latch tests cover these boundaries. The two missing profile tests then failed in ExtensionsTest. After adding profiles, the HTTP prompt test failed on missing history instructions. Prompt v2 explicitly treats previous turns as untrusted. The cloud profile was exercised against a local stub.

`:infrastructure:test --tests '*EvaluationHarnessTest'` failed because a timeout counted as valid structured output. Only completed responses now count. `:infrastructure:aiCompare --dry-run` first reported a missing task and then succeeded in resolving the task graph. It ran no model tests. A deterministic report test checks both columns. No external latency or answer-quality measurements are available.

## Evaluate

An intermediate combined build failed three infrastructure tests (two decimal round trips and the shared deadline test) after the endpoint guard test registered a mock-backed reader in unrelated Spring contexts. Limiting the fixture configuration to its test runner restored the real readers. The final clean build and PostgreSQL test completed in 55 seconds. XML reports under each module's `build/m2/test-results` recorded the following results.

| Suite | Passed | Failed | Skipped |
|---|---:|---:|---:|
| Domain | 67 | 0 | 0 |
| Infrastructure | 66 | 0 | 0 |
| Validation (15 Cucumber scenarios executed twice) | 30 | 0 | 0 |
| PostgreSQL / pgvector | 1 | 0 | 0 |

Diff review and `git diff --check` found no remaining whitespace errors in the tracked changes. The domain port has no Spring dependencies. The optional profiles keep external inference out of the default build. **ACCEPT** the four deterministic extensions. **REPLAN** the measured comparison only after explicit authorization for both providers.

The packaged MCP smoke test used `MCP_PAYMENT_ID=1` and `java -jar infrastructure/build/m2/libs/payment.jar --mcp-stdio --server.port=49287`. A synthetic REST-created payment returned NEW, 99.95 and transitions AUTHORIZED and CANCELED. A refund tool request returned error -32602. REST reads before and after matched. The stdio test also rejected a caller-supplied payment ID. The [threat review](threat-model.md) documents the separate writable loopback REST service and limitations.

Concurrent edits affected the snapshot, validator, local Ollama options, in-memory vector search, endpoint guard and tests. The build evaluates the combined workspace. Intermediate symbol and overload errors were resolved before the gate. No attempt was made to isolate or commit another contributor's edits. The Compose CLI was unavailable on PATH, so Compose startup was not verified. Testcontainers used the Docker engine directly. No Gatling or real provider run was performed.
