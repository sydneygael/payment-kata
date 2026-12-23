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

The default server uses virtual threads and an in-memory payment repository. To use JPA with the embedded H2 database, add `--app.payment.storage.type=jpa` to the Java command. Both modes lose data on shutdown. Neither requires an external database, model or API key. PostgreSQL support is deferred pending a runtime driver and integration tests.

Check [health](http://127.0.0.1:9090/actuator/health), [OpenAPI](http://127.0.0.1:9090/v3/api-docs) and [Swagger UI](http://127.0.0.1:9090/swagger-ui/index.html).

For a separate local smoke test, start a fresh default server and run `./gradlew :perf-test:gatling` in another terminal. It sends 10 creates and 10 list requests per second for one minute to localhost:9090. Check the failed request count in `perf-test/build/gatling-results/<run>/index.html`. This simulation runs separately from CI.

See the [SPEC-001 verification record](specs/001-spring-boot-migration/verification.md) for before/after results and rollback.

## Submission

The API must be built in English.

The code must be delivered as a project accessible via a public Git repository (Github, Gitlab, or similar). If this is not possible, please contact us in advance.

Feel free to ask us any questions or clarifications about the exercise.
