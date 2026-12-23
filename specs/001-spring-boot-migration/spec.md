# SPEC-001 — Spring Boot 4.2 migration

Status: implemented and [verified locally](verification.md) | 2026-12-23 | Prerequisite of SPEC-002

## Baseline (main, 292b8b70)
- Kotlin Gradle DSL; Java toolchain 25; Gradle wrapper 9.3.1.
- Root Boot plugin and Boot dependency platform both pin 4.0.6.
- Modules: domain, infrastructure, validation-test, perf-test.
- Infrastructure: MVC, REST client, Batch, JPA, H2, Actuator, springdoc 2.5.0. Default storage is in-memory; JPA/H2 is selectable. PostgreSQL configuration exists but its runtime support must be verified.
- Existing REST contract: POST/GET /payments, GET/PUT /payments/{id}; responses currently use HTTP 200 on success. Keep compatibility.
- CI uses JDK 25 and ./gradlew build.

## Target
Pin Boot 4.2.1 and Spring AI 2.1.1 (SPEC-002), stable releases. Keep Java 25 and Gradle 9.3.1. Springdoc 3.3.0 is a compatible candidate for Boot 4.2; validate resolution and endpoints. Do not mix Boot dependency versions. No milestones, snapshots or dynamic versions.

## Implementation plan (separate commit/PR from AI features)
1. Record baseline build/test outcomes, test count, Cucumber results and any pre-existing failures. Run ./gradlew clean build on JDK 25, capture dependency insight. Do not conceal failures.
2. Update the Boot plugin and Boot BOM together; centralize versions if feasible without changing module boundaries. Inspect Gradle dependency resolution in infrastructure and validation-test.
3. Review Boot 4.1 and 4.2 upgrade notes and reconcile starter, test module and configuration changes. Replace incompatible APIs only where needed. Keep virtual threads enabled.
4. Upgrade both springdoc artifacts consistently; avoid duplicate transitive dependencies if unnecessary. Test /v3/api-docs and Swagger UI.
5. Review Jackson 2 vs Jackson 3. Existing BeanConfiguration imports com.fasterxml.jackson.databind.ObjectMapper; validation-test explicitly uses Jackson 2. Decide based on actual use: migrate to managed Jackson 3 or document isolated legacy requirement. Do not mechanically replace imports in unrelated APIs or alter JSON field names. Verify request/response serialization including BigDecimal.
6. Verify in-memory and JPA/H2 modes, application bootstrap, Batch/Actuator, and existing tests. Check Cucumber 7.30.0 and Gatling 3.11.4 against resolved dependencies/JDK; upgrade only if compatibility requires it. Do not enable external DB or network in the default build. PostgreSQL remains optional until driver and integration test are verified.
7. Update README with version matrix and commands. Record any intentionally deferred issue and rollback steps (revert migration commit).

## Acceptance criteria
- ./gradlew clean build succeeds across all four modules on JDK 25; same business scenarios remain covered, no tests disabled to pass.
- Existing API methods, JSON property names, money precision, HTTP status codes and payment transition behavior remain compatible. Cucumber scenarios for credit card, PayPal and listing pass.
- Server starts with AI disabled/no keys; H2 and default in-memory paths work. JPA adapter passes integration tests; Swagger docs and health endpoint respond.
- Gradle dependencies/dependencyInsight show one Boot line; no unreviewed critical dependency issues or unexplained Jackson conflicts.
- Run a documented local Gatling smoke test against a started app separately from CI; record baseline vs migrated build without inventing performance results.
- Migration changes committed independently, reviewed before adding Spring AI.

## Official references (checked 2026-12-23)
- https://spring.io/blog/2026/11/19/spring-boot-4-2-0-available-now/
- https://spring.io/authors/mhalbritter/ (4.2.1 announcement, Dec 17)
- https://spring.io/blog/2026/12/18/spring-ai-2-1-1-and-2-0-4-available-now/
- https://docs.spring.io/spring-boot/system-requirements.html
- https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot
- https://github.com/spring-projects/spring-boot/wiki
