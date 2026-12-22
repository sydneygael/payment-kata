# Spec-driven development

1. [SPEC-001 — Spring Boot 4.2 migration](001-spring-boot-migration/spec.md)
2. [SPEC-002 — Payment AI Investigator](002-payment-ai-assistant/spec.md)
   - [Architecture](002-payment-ai-assistant/architecture.md)
   - [Tasks and verification](002-payment-ai-assistant/tasks.md)

Target: Spring Boot 4.2.1 / Spring AI 2.1.1 / Java 25 / existing Gradle 9.3.1. Migration first, assistant second. These are proposed implementation specifications, not implemented features. Keep the existing payment REST API and its domain rules unchanged. Start with read-only local AI over synthetic data; add optional infrastructure only after MVP acceptance. All code, spec identifiers and public API contracts in English, consistent with the exercise.
