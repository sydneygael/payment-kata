# Spec-driven development

1. [SPEC-001 — Spring Boot 4.2 migration](001-spring-boot-migration/spec.md)
2. [SPEC-002 — Payment AI Investigator](002-payment-ai-assistant/spec.md)
   - [Architecture](002-payment-ai-assistant/architecture.md)
   - [Tasks and verification](002-payment-ai-assistant/tasks.md)

Spring Boot 4.2.1 on Java 25 and Gradle 9.3.1 has been [verified locally](001-spring-boot-migration/verification.md). The Spring AI 2.1.1 read-only assistant (SPEC-002 M1) is implemented and [verified with deterministic tests](002-payment-ai-assistant/verification.md); its real-model evaluation has not been run yet. Keep the existing payment REST API and its domain rules unchanged. Start with read-only local AI over synthetic data; add optional infrastructure only after MVP acceptance. All code, spec identifiers and public API contracts in English, consistent with the exercise.
