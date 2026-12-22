# AGENTS.md — Engineering workflow

These instructions apply to all agents and contributors working in this repository. TDD and Plan → Act → Evaluate are mandatory, not optional. Read the relevant specifications and existing code before making changes. CLAUDE.md complements this file; this file is the canonical development workflow.

## 1. Plan → Act → Evaluate (repeat for every small change)

### PLAN
- Read README.md, specs/README.md, the applicable specification, acceptance criteria, current implementation and existing tests.
- Understand the business context, architecture boundaries, dependencies and affected contracts. Identify uncertainties; ask for clarification if a decision would change scope or business behavior.
- Select one small, verifiable objective; describe the expected behavior, test cases (normal, edge and failure cases), affected files, risk and verification commands.
- Record baseline test/build results, including pre-existing failures. For framework migration, document baseline behavior and pin compatible versions before modifying dependencies.
- Define success criteria before changing production code. Do not start a later milestone until the preceding gate has passed.

### ACT — mandatory TDD: Red → Green → Refactor
1. RED: Add or extend a test for the expected behavior before implementing it. Run the focused test and observe it fail for the intended missing behavior, not an unrelated environment/compilation error.
2. GREEN: Implement the smallest production change that satisfies the test while preserving existing behavior. Run the focused test and relevant regression tests.
3. REFACTOR: Improve design, naming, duplication and architecture without changing observable behavior. Keep the tests passing; rerun them after each meaningful refactor.
- Repeat these steps in small increments. A new behavior or bug fix is not complete without a regression test that would catch the defect.
- For dependency-only migrations, configuration or pure refactoring where a behavioral RED cannot honestly be reproduced, use existing characterization tests or add missing contract tests first; run them before and after the change. Explicitly document the reason and evidence. Never fabricate a failing test or disable tests to force a RED/GREEN cycle.
- Do not implement the whole feature then retroactively write tests. Do not weaken assertions, change expected results just to match generated code, or add tests coupled to implementation details.
- Keep commits focused and retain the existing Java 25, Gradle Kotlin DSL, module boundaries and public API.

### EVALUATE
- Run the focused tests, module integration tests and relevant end-to-end/acceptance tests. Run ./gradlew clean build on JDK 25 at the milestone/PR gate; report exact commands, actual pass/fail/skip counts and existing failures. Never claim a test ran if it did not.
- Compare observed behavior with acceptance criteria and planned outcome. Review the diff independently for regression, architecture violations, performance, security, error handling and maintainability.
- For AI features, also evaluate real model behavior separately from deterministic tests: factual correctness, citation validity and support, structured output, tool authorization, prompt-injection resistance, failure and latency. Record model/provider/version, prompt/fixture version, metrics and limitations. Only explicitly opted-in evaluation may call models; default CI must remain model/key/network independent for inference.
- Decide: ACCEPT only if criteria and applicable gates are met; otherwise REPLAN using observed evidence and repeat. If requirements or context changed, revise the plan and acceptance criteria with explicit justification; do not blindly continue the original plan.
- Document the summary in the PR and update task checklists only when verified.

## 2. Testing strategy
- Domain: JUnit/AssertJ for actual business rules, monetary precision, allowed transitions and edge cases. Keep tests deterministic and framework-independent.
- Infrastructure: use real in-memory/JPA-H2 behavior and integration tests for serialization, persistence and wiring. Use Testcontainers where appropriate for optional external infrastructure. Mocks/stubs are useful at external boundaries but cannot substitute for integration/contract evidence.
- Acceptance: existing Cucumber payment scenarios remain intact; add assistant scenarios for read-only access, unavailable evidence, invalid requests, prompt injection, timeout and concurrent isolation.
- AI adapters: scripted HTTP model responses for deterministic contracts and tool execution, plus separate opt-in real-model evaluations against versioned golden fixtures. LLM-as-judge is supplemental, not the sole oracle.
- Performance: compare measured baseline and new behavior with Gatling or targeted timing; report actual results and environment; do not invent productivity or latency gains.

## 3. Repository-specific constraints
- Migrate Spring Boot to 4.2.1 first (SPEC-001); only after the migration gate implement Spring AI 2.1.1 (SPEC-002).
- Preserve the existing payment domain and hexagonal boundaries. No Spring AI dependencies/prompts in domain. Java determines status, transitions and amounts; the model cannot override them.
- Assistant is strictly read-only; no payment modification, arbitrary SQL/HTTP/shell or cross-payment accesses. Report unknown evidence as unknown; cite only verified sources.
- No production/customer data, credentials, or copied employer code. Use synthetic fixtures; keep model and sensitive logging disabled by default.
- All code, test names, API contracts and new specifications in English. Use official documentation for version and API choices.

## 4. Required PR evidence (concise)
For each task or PR include:
- Plan: specification/acceptance IDs, scope and risks.
- Act: RED (or documented characterization equivalent), GREEN, REFACTOR; actual commands/outcomes.
- Evaluate: regression and acceptance evidence, AI eval results when applicable, diff review, outstanding risks and limitations, result (ACCEPT or REPLAN).
No completion without an honest verification record.

## 5. GitHub code review
- Use the repository skill `.agents/skills/github-code-review/SKILL.md` (Codex) or `.claude/skills/github-code-review/SKILL.md` (Claude Code) for PR reviews through the configured GitHub MCP server. The latter is the shared canonical workflow.
- Review independently using Plan → Act → Evaluate; validate TDD evidence, actual tests, specs and CI at the pinned PR head. Default to read-only findings; submit review comments only on explicit request. No automatic approval or merge.
