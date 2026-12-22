# Repository instructions for AI-assisted development

## Mandatory workflow
- Read and follow [AGENTS.md](AGENTS.md), the canonical instructions for mandatory TDD and Plan → Act → Evaluate. Apply them to every change, including the migration; document characterization-test exceptions honestly.

## Read before implementation
- README.md (OnePay business contract).
- specs/README.md and SPEC-001, then SPEC-002 spec, architecture and tasks.
- Inspect actual files, Gradle modules and test outcomes before editing. If specs conflict with observed code explain discrepancy and ask when it changes requirements.

## Workflow
1. Confirm objective, constraints and acceptance criteria; propose a small implementation plan.
2. Migration first: baseline build, Boot 4.2.1 and compatibility changes; no AI features in the migration commit.
3. Follow mandatory TDD (Red → Green → Refactor) per AGENTS.md; verify behavior with real domain and storage integration, not only mocks.
4. Apply minimal changes; preserve Java 25, Kotlin Gradle DSL and existing module/port boundaries.
5. Run relevant tests then ./gradlew clean build; report actual outputs, unrun tests and failures. Record evidence in PR and update tasks only after verification.
6. Review diff for regressions, data exposure, hallucinated sources, dependency conflicts and scope creep. Never claim success without evidence.
7. Keep commits focused and do not merge/push destructive changes without explicit direction.

## Non-negotiable constraints
- Never introduce Spring AI dependencies or model prompts into the domain. Domain rules, amount and state are authoritative.
- Assistant is read-only. No create/modify/delete payment tools, no arbitrary SQL/HTTP/shell, no cross-payment access. Missing evidence is explicitly unknown.
- Default CI/startup works without LLM, credentials, vector DB or paid inference. Opt-in real evaluation only.
- No production data, copied employer code, secrets or sensitive logs. Synthetic fixtures only.
- Use released versions pinned through BOMs; consult official documentation and verify compatibility. Do not silently use incubating APIs or change the requested versions.
- Public API and code in English; document limitations and explicitly label simulated events.

## GitHub code review
Use `/github-code-review` or load `.claude/skills/github-code-review/SKILL.md` to review pull requests via the configured GitHub MCP server. Report evidence-based findings; publish only on explicit request. Follow AGENTS.md.
