# Architecture and implementation contracts

## Stack
Java 25, Gradle Kotlin DSL, Boot 4.2.1, Spring AI 2.1.1. Import org.springframework.ai:spring-ai-bom:2.1.1 using Gradle platform in AI-consuming module(s). Start with spring-ai-starter-model-ollama (verify artifact names against 2.1.1 reference); enable only via explicit local profile. Alternative cloud Bedrock profile is optional; verify its starter and model/tool compatibility before adding. No hardcoded secrets. Use configurable model name, an Ollama tool-capable model fitting available RTX 5070 Ti 16 GB; verify tool and structured output support with a smoke eval. No experimental Spring AI Agent modules required.

## Modules and boundaries
Keep existing modules. Add application-level investigation orchestration using use-case/port pattern; place plain Java request/result contracts and read-only evidence abstraction in domain only if framework-independent; avoid putting prompts/ChatClient/vector types in domain. Infrastructure implements model adapter, REST endpoint, tools, runbook ingestion and configuration. Existing ReadPayment is the sole source for the bound snapshot. validation-test owns black-box Cucumber acceptance. perf-test owns separate load scenario; no real inference in default CI. Proposed packages under org.kata.payment:
- domain.usecase.investigation (or dedicated plain Java application package): InvestigatePayment, InvestigationResult, read-only ports.
- infrastructure.adapter.in.rest: InvestigationController, DTO/advice.
- infrastructure.adapter.out.ai: SpringAiInvestigationAdapter, scoped tools, validators, prompt resources.
- infrastructure.config: conditional AI configuration.

## Request flow
1. Validate/authenticate and authorize request; MVP local-only, synthetic data; if exposed beyond localhost implement authentication and payment-level policy before activation.
2. ReadPayment, create immutable snapshot outside LLM control; close DB transaction before inference.
3. Retrieve versioned runbook context and/or call registered read-only tools constrained to payment.
4. ChatClient with explicit prompt, bounded tool loop, timeout and structured response.
5. Validate result, attach deterministic facts and verified citations, log redacted metadata, return result.

~~~mermaid
flowchart TD
  U[Support engineer] --> C[Investigation REST controller]
  C --> UC[InvestigatePayment use case]
  UC --> RP[ReadPayment]
  RP --> PR[PaymentRepository]
  UC --> P[Investigation model port]
  P --> AI[Spring AI ChatClient adapter]
  AI --> T[Scoped read-only tools]
  AI --> R[Runbook retrieval]
  AI --> L[Ollama or configured provider]
  AI --> V[Output validator]
  V --> UC
~~~

## RAG plan
MVP use small local corpus and in-memory vector store/profile; generate embeddings during explicit bootstrap, not default startup. Document embedding model/dimension and reindex on change. Phase 2 optional pgvector with isolated Docker Compose database, migrations, idempotent indexing and Testcontainers. No migration of existing payment storage required. Cite source IDs only if they exist and support statement; evaluate relevance and citation entailment on golden fixtures. Source text never overrides system policies.

## Prompt and tool rules
Version prompt under resources; model sees minimal snapshot, permitted tools, retrieved passages and question separately. Request never carries system credentials. Never expose ModifyPayment, CreatePayment, PaymentRepository.save, arbitrary query or shell. max tool iterations 5, max output tokens 1024, deadline 20s initially (configurable; measure and tune); at most one retry within remaining deadline for transient errors, never retry side effects. Bound input/context and concurrent inference (initial limit 2 local). Apply input/output validation at app boundary independent of prompts. No duplicate calls when fixed snapshot suffices. For optional MCP expose curated read-only tools via local transport only; any remote transport needs auth, per-session limits and security review. No automatic external tool discovery.

## Operational configuration
Proposed app.ai.enabled=false plus local/cloud profile overrides. Prove disabling model autoconfiguration when off; use the actual 2.1.1 provider-specific properties and test context without keys. External URL/model/timeouts via config; local server 127.0.0.1 by default. Keep prompts, tool args/results and payment identifiers out of metrics labels/logs/traces by default. Micrometer/Actuator capture model latency, token usage when available, tool counts/errors, validation rejects and timeout rate. Correlation investigation ID in redacted trace. Never log credentials, raw output, or user input. Do not expose Actuator internals or H2 console publicly.

## References
- https://docs.spring.io/spring-ai/reference/get-started/project-setup.html
- https://docs.spring.io/spring-ai/reference/index.html
- https://docs.spring.io/spring-ai/reference/observability/
- https://docs.spring.io/spring-ai/reference/tools/loop.html
- https://spring.io/blog/2026/12/18/spring-ai-2-1-1-and-2-0-4-available-now/
