# Agent instructions

## Project scope
- This repository is the Java backend for a verifiable analog-circuit agent.
- Keep the first release as a modular monolith. Do not add services or infrastructure without a concrete use case.
- Use Java 21, Spring Boot, LangChain4j, MyBatis-Plus, Flyway, MySQL, RabbitMQ, and Redis.
- Never describe a preflight check as an SPICE simulation. Only mark simulation verified when ngspice evidence exists.
- Knowledge architecture is LLM Wiki: generated facts require traceable source evidence and page versions. Keep retrieval as a serving mechanism; do not equate LLM Wiki with removing search/RAG retrieval.

## Code conventions
- Use package-by-feature under `com.analog.circuit`; keep HTTP mapping in controllers and business rules in services/domain objects.
- Use constructor injection, immutable request/response records, Bean Validation, and explicit API status codes.
- Persist schema changes as forward-only Flyway migrations. Do not use Hibernate or automatic schema mutation.
- Use MyBatis-Plus mappers for persistence; avoid raw SQL except where locking or queue claiming needs it, and explain those queries.
- Wrap multi-row business changes in Spring transactions. Never call RabbitMQ inside a database transaction for task publication; use the transactional outbox.
- Design consumers for at-least-once delivery. Make handlers idempotent and keep retry/dead-letter behavior explicit.
- Use Redis only for a defined cross-request concern such as distributed rate limits or short-lived coordination; do not cache without a key/TTL/invalidation plan.
- Keep secrets in environment variables. Never commit `.env`, tokens, credentials, or production data.
- Keep classes focused and names explicit. Avoid hidden fallback behavior and magic status transitions.

## Verification before delivery
- Run `mvn test` (or the Maven wrapper when added) after Java changes.
- Run `docker compose config --quiet` after Compose changes.
- When infrastructure is available, run the application and verify Flyway startup plus task create/idempotent replay/conflict/status flows against MySQL and RabbitMQ.
- Report checks that could not run and why. Do not claim unexecuted integration tests passed.
- Update `docs/PRD.md` and `docs/TECHNICAL_DESIGN.md` when user-visible behavior, persistence, or messaging contracts change.
