# SPEC-001 verification · 2026-12-23

## Plan

Preserve the payment HTTP and money contracts, both repository modes and virtual threads. Validate startup, Batch, Actuator and OpenAPI before any AI work. Baseline HEAD was `adc689c` (documentation and workflow additions since `292b8b7`). Windows, Temurin 25.0.3, Gradle 9.3.1. Java and Gradle caches required execution outside the sandbox.

## Act

The dependency upgrade uses characterization tests since no business behavior should change. The added Spring Boot tests use MockMvc and real repositories. On Boot 4.0.6, 6/10 passed and 4 failed. Both OpenAPI checks returned 500. In JPA mode the missing-ID and create requests returned 500 because H2 discarded the schema between connections. The adapter test already used a different URL with a persistent in-memory database.

Adding `DB_CLOSE_DELAY=-1` to the embedded URL kept the schema alive for the JVM lifetime. The two JPA regressions and existing adapter test passed on 4.0.6. After the Boot and springdoc upgrade, all 10 checks passed. They also passed after extending the decimal round trip (19.985 to 19.98, HALF_EVEN) through update and listing.

Reviewed the [4.1 notes](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.1-Release-Notes), [4.2 notes](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.2-Release-Notes), [Boot BOM usage](https://docs.spring.io/spring-boot/gradle-plugin/managing-dependencies.html) and [springdoc matrix](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot). The application uses the MVC starter, the UI starter brings in the API, and Boot supplies the JSON mapper. No custom JPA bootstrap mode, forwarded header or Tomcat setting required migration.

## Commands

In PowerShell the wrapper invocation was the following, with the task arguments below appended. A separate project cache avoided touching tracked Gradle metadata. Gatling used `payment-kata-smoke` as its cache directory.

```powershell
& "$env:JAVA_HOME/bin/java.exe" -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --project-cache-dir "$env:TEMP/payment-kata-gradle" clean build
```

```sh
./gradlew clean build
./gradlew :infrastructure:test --tests '*PaymentApplicationTest'
./gradlew :infrastructure:test --tests '*JpaPaymentApplicationTest.reportsMissingPayment' --tests '*JpaPaymentApplicationTest.preservesDecimalPricesAcrossRequests' --tests '*PaymentJpaAdapterTest'
./gradlew :infrastructure:test --tests '*PaymentApplicationTest' :validation-test:test
./gradlew :infrastructure:dependencyInsight --configuration runtimeClasspath --dependency org.springframework.boot:spring-boot --single-path :validation-test:dependencyInsight --configuration testRuntimeClasspath --dependency org.springframework.boot:spring-boot --single-path :infrastructure:dependencies --configuration runtimeClasspath :validation-test:dependencies --configuration testRuntimeClasspath
# Final resolution also included :validation-test:test and :perf-test:dependencies --configuration testRuntimeClasspath
java -jar infrastructure/build/libs/payment.jar --server.address=127.0.0.1
# Separate terminal
./gradlew :perf-test:gatling --console plain
```

## Evaluate

| Clean build | Domain | Infrastructure | Validation | Perf JUnit | Passed | Failed | Skipped |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 4.0.6 | 13 | 5 | 6 | 0 | 24 | 0 | 0 |
| 4.2.1 | 13 | 15 | 6 | 0 | 34 | 0 | 0 |

Both builds passed. The existing runner and engine execute the same three Cucumber scenarios twice. Both reports show credit card authorization/capture, PayPal cancellation and listing passing. No scenario or test was disabled.

Dependency reports show Boot 4.0.6 before and only 4.2.1 selected after, including springdoc's requests for 4.2.0. No unresolved dependencies. The previous application included Databind 2.21.2 and 3.1.2. Both application and validation now resolve Databind 3.1.9. The enforced test BOM aligned springdoc's YAML dependency, which initially pulled 3.2.3 into validation. Jackson annotations retain the shared 2.21 artifact. Databind 2.21.9 remains isolated to Gatling. The PostgreSQL driver is absent. Reviewed [Spring advisories](https://spring.io/security/) and the resolved graph. No full vulnerability scan was performed.

### Local Gatling smoke

Fresh default JAR, same host, 60 seconds at 10 POST and 10 GET requests per second, synthetic payments.

| Boot | OK | Failed | Mean | p50 | p95 | p99 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 4.0.6 | 1200 | 0 | 7 ms | 5 ms | 15 ms | 34 ms |
| 4.2.1 | 1200 | 0 | 5 ms | 4 ms | 11 ms | 18 ms |

One run per version cannot establish a performance improvement. The migrated JAR returned HTTP 200 for OpenAPI, Swagger UI and Actuator health (UP). Batch started without a configured job. JDK native-access and Akka Unsafe warnings remain non-blocking.

**Decision — ACCEPT locally.** Diff review found no change to domain rules, DTOs, module boundaries or virtual threads. PostgreSQL, remote CI and independent PR approval remain outside this local verification. No Spring AI code or model calls.

**Rollback.** Revert the isolated SPEC-001 commit with `git revert <migration-commit>`, run `./gradlew clean build` on JDK 25 and restart the rebuilt JAR. This also restores the previous H2 lifetime and OpenAPI failures.
