# LeadScout-AI

LeadScout-AI is a full-stack B2B lead discovery workspace built with Spring Boot, React, JPA/Hibernate, and PostgreSQL.

## Project layout

- `backend/lead-scout`: Spring Boot REST API and persistence layer
- `frontend`: React/TypeScript UI based on the Stitch reference folder
- `stitch_leadscout_ai_platform_ui_ux`: Original read-only UI/UX reference

## Requirements

- Java 21
- Maven or the included Maven wrapper
- Node.js 22+ and npm
- PostgreSQL 17+ (or a compatible supported PostgreSQL version)
- Optional: Serper API key for live company discovery
- Optional: Gemini or OpenAI-compatible LLM credentials

## Backend

```bash
cd backend/lead-scout
cp -n ../../.env.example ../../.env
# Edit ../../.env with PostgreSQL credentials and any provider API keys.
./mvnw spring-boot:run
```

The backend loads settings from the repository-root `.env` file (which is ignored
by Git). PostgreSQL is the default database; set `DB_HOST`, `DB_PORT`, `DB_NAME`,
`DB_USERNAME`, and `DB_PASSWORD` there. Flyway applies the PostgreSQL migrations
from `backend/lead-scout/src/main/resources/db/migration-postgresql/` before
Hibernate validates the schema. The app fails startup if the PostgreSQL
connection is unavailable; there is no automatic H2 fallback.

For a new local database, create an application role and database using your
PostgreSQL administration account:

```sql
CREATE ROLE leadscout LOGIN PASSWORD 'replace-with-a-local-password';
CREATE DATABASE leadscout OWNER leadscout;
```

Set `DB_USERNAME` and `DB_PASSWORD` in `.env` to match that role. Do not put
real credentials in source control. The application uses HikariCP and keeps
`spring.jpa.hibernate.ddl-auto=validate`; Flyway creates the schema on first
startup and is the only schema writer. H2 is a test-scoped dependency and is
not available as a runtime fallback.

Backend health: `http://localhost:8080/actuator/health`

## Frontend

```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Set `VITE_API_URL` to an alternate backend URL if required.

```bash
cp .env.example .env
```

## Build and test

```bash
cd backend/lead-scout
./mvnw test

cd ../../frontend
npm run build
npm test
```

## External integrations

Set `SERPER_API_KEY` for live discovery. Serper is separate from LLM providers.
The root `.env.example` has a Gemini-ready configuration; copy it to `.env` and
replace `GEMINI_API_KEY` with your key. The backend defaults to native Gemini,
which uses the official Gemini API URL when `LLM_BASE_URL` is blank.

The backend supports native Gemini and any provider that implements the OpenAI
Chat Completions and embeddings APIs. Configure chat and embeddings independently:

```bash
export LLM_PROVIDER=gemini
export GEMINI_API_KEY='your-gemini-api-key'
export LLM_MODEL=gemini-4-neon
export EMBEDDING_PROVIDER=gemini
export EMBEDDING_MODEL=gemini-embedding-001
```

Gemini uses the Google Generative Language API automatically. For an
OpenAI-compatible provider, set `LLM_PROVIDER=openai-compatible`, `LLM_BASE_URL`,
`LLM_API_KEY`, and `LLM_MODEL`. Embeddings default to the same provider and
credentials; set `EMBEDDING_PROVIDER`, `EMBEDDING_BASE_URL`, `EMBEDDING_API_KEY`,
and `EMBEDDING_MODEL` separately when needed. For example:

```bash
export LLM_PROVIDER=openai-compatible
export LLM_BASE_URL='https://your-provider.example/v1'
export LLM_API_KEY='your-provider-api-key'
export LLM_MODEL='your-chat-model'
export EMBEDDING_MODEL='your-embedding-model'
```

Set `SERPER_API_KEY` separately if the pipeline should discover companies through
live search. Start the backend from the same terminal after exporting credentials.
Candidate filtering can be tuned with `SERPER_EXCLUDED_DOMAINS`, a comma-separated
domain list; candidates also need title/snippet relevance to the requested search.

Keep all API keys in environment variables, not in this file. RAG indexing is
optional and runs asynchronously after lead persistence; an embedding-provider
failure is logged without rolling back discovered leads. Indexing jobs are
deduplicated by company and embedding profile, retry transient failures, and are
visible through the owner-scoped `GET /api/pipeline/rag-indexing` endpoint.
Configure `RAG_INDEXING_WORKER_THREADS` (default `2`),
`RAG_INDEXING_QUEUE_CAPACITY` (default `50`), `RAG_INDEXING_MAX_ATTEMPTS`
(default `3`), `RAG_INDEXING_RETRY_BASE_DELAY_MS` (default `1000`), and
`RAG_INDEXING_STALE_RUNNING_TIMEOUT_MS` (default `300000`) to tune it.
Pipeline jobs use a separate database-backed queue and bounded worker pool.
Configure `PIPELINE_WORKER_THREADS` (default `2`), `PIPELINE_QUEUE_CAPACITY`
(default `50`), and `PIPELINE_POLL_INTERVAL_MS` (default `1000`) to tune it.
Website research only connects to publicly routable addresses, revalidates every
redirect destination, observes robots.txt, and throttles requests per host.
Configure `RESEARCH_TIMEOUT_MS` (default `8000`), `RESEARCH_MAX_RESPONSE_BYTES`
(default `2097152`), `RESEARCH_DOMAIN_DELAY_MS` (default `1000`),
`RESEARCH_RETRY_MAX_ATTEMPTS` (default `2`), and
`RESEARCH_RETRY_BASE_DELAY_MS` (default `200`) to tune request limits.
Per-company scrape status, timestamp, failure category, and details are stored
and returned by the lead API.
Stored vectors are isolated by provider,
endpoint, and model, so switching embedding providers will index compatible
vectors rather than mixing dimensions or vector spaces.
Existing leads need a fresh pipeline run to generate vectors for a newly selected
embedding provider/model.
AI analysis, strategy, and outreach use versioned prompt templates, validate
strict JSON outputs, and retain versioned results with claim-level source
citations. Provider calls use bounded retries and a circuit breaker; configure
`LLM_RETRY_MAX_ATTEMPTS` (3), `LLM_RETRY_BASE_DELAY_MS` (200),
`LLM_CIRCUIT_FAILURE_THRESHOLD` (5), and `LLM_CIRCUIT_OPEN_MS` (30000).
`POST /api/leads/{id}/ai-workflow` runs analysis, strategy, then creates an
unsent outreach draft. The response marks the draft as requiring human approval.

Lead discovery works independently from qualification. Evidence-based
qualification requires a configured chat provider and a product/service
description in the pipeline's qualification context. Missing context or research
is surfaced as `INSUFFICIENT_DATA`; provider and invalid-response failures are
surfaced as `FAILED`. The backend validates cited evidence, calculates the
weighted score, and classifies qualified leads deterministically. Existing
pre-model scores are marked and displayed as legacy. Configure the default HOT
and WARM thresholds with `QUALIFICATION_HOT_THRESHOLD` (75) and
`QUALIFICATION_WARM_THRESHOLD` (45). Unknown mandatory criteria prevent a
classification; a verified mandatory criterion that is not met forces a COLD
category even if the point total crosses the HOT threshold.

## PostgreSQL and Flyway

The PostgreSQL-specific Flyway baseline is in
`backend/lead-scout/src/main/resources/db/migration-postgresql/`. It creates
the current application schema in a fresh database; no H2 data is imported.
The historical MySQL migrations in `src/main/resources/db/migration/` remain
for the opt-in `mysql` profile and are not used by the default PostgreSQL
configuration.

PostgreSQL integration tests use Testcontainers to verify Flyway, Hibernate
schema validation, authentication, persistence and RAG retrieval against
PostgreSQL. H2 is used only by test-scoped compatibility/migration tests.

## API overview

- `POST /api/auth/register`
- `POST /api/auth/login`
- `GET /api/auth/me`
- `GET /api/dashboard`
- `POST /api/pipeline/runs` (returns `202 Accepted` with a run ID)
- `GET /api/pipeline/runs/{runId}` (poll terminal status, stage metrics, and results)
- `GET /api/pipeline/runs/{runId}/logs` (owner-scoped execution logs)
- `GET /api/pipeline/rag-indexing` (owner-scoped asynchronous indexing status)
- `GET /api/leads`
- `GET /api/leads/{id}`
- `POST /api/leads/{id}/qualification` (owner-scoped requalification; optional qualification-context JSON body)
- `POST /api/leads/{id}/analysis`
- `POST /api/leads/{id}/strategy`
- `POST /api/leads/{id}/outreach/generate`
- `POST /api/leads/{id}/ai-workflow` (run the AI stages in order; creates a review-only draft)
- `PATCH /api/leads/{id}/status`
- `PATCH /api/leads/{id}/outreach`
- `GET /api/leads/export.csv`

All lead and pipeline endpoints require `Authorization: Bearer <JWT>`.

## Security and limitations

- Passwords use BCrypt; APIs use JWT authentication.
- Lead data is scoped to the authenticated user.
- Discovery industry/location filters are separate from verified company attributes and qualification targets.
- Qualification evidence, scoring breakdowns, context snapshots, failures, and requalification attempts are persisted.
- Direct URL extraction uses Jsoup and a public-site timeout.
- Outreach drafts always require human review and are not sent automatically.
- Live LLM and vector/RAG storage still require provider credentials and service configuration.
