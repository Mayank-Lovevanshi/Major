# LeadScout-AI

LeadScout-AI is a full-stack B2B lead discovery workspace built with Spring Boot, React, JPA/Hibernate, and MySQL/H2.

## Project layout

- `backend/lead-scout`: Spring Boot REST API and persistence layer
- `frontend`: React/TypeScript UI based on the Stitch reference folder
- `stitch_leadscout_ai_platform_ui_ux`: Original read-only UI/UX reference

## Requirements

- Java 21
- Maven or the included Maven wrapper
- Node.js 22+ and npm
- Optional: MySQL 8+
- Optional: Serper API key for live company discovery
- Optional: Gemini or OpenAI-compatible LLM credentials

## Backend

```bash
cd backend/lead-scout
./mvnw spring-boot:run
```

The backend uses H2 by default at `./data/leadscout`. MySQL can be enabled with:

```bash
export SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3306/leadscout?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
export SPRING_DATASOURCE_USERNAME='leadscout'
export SPRING_DATASOURCE_PASSWORD='change-me'
export SPRING_DATASOURCE_DRIVER='com.mysql.cj.jdbc.Driver'
export JWT_SECRET='a-long-random-secret-at-least-64-characters-for-production'
./mvnw spring-boot:run
```

Create the MySQL database before startup:

```sql
CREATE DATABASE leadscout CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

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

Keep all API keys in environment variables, not in this file. RAG indexing is
optional and runs asynchronously after lead persistence; an embedding-provider
failure is logged without rolling back discovered leads. Pipeline jobs use a
database-backed queue and a bounded worker pool. Configure `PIPELINE_WORKER_THREADS`
(default `2`), `PIPELINE_QUEUE_CAPACITY` (default `50`), and
`PIPELINE_POLL_INTERVAL_MS` (default `1000`) to tune it.
Stored vectors are isolated by provider,
endpoint, and model, so switching embedding providers will index compatible
vectors rather than mixing dimensions or vector spaces.
Existing leads need a fresh pipeline run to generate vectors for a newly selected
embedding provider/model.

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

## MySQL and Flyway

Start with the MySQL profile:

```bash
export SPRING_PROFILES_ACTIVE=mysql
export SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3306/leadscout?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
export SPRING_DATASOURCE_USERNAME='leadscout'
export SPRING_DATASOURCE_PASSWORD='change-me'
./mvnw spring-boot:run
```

Flyway migrations are in `src/main/resources/db/migration/`.

## API overview

- `POST /api/auth/register`
- `POST /api/auth/login`
- `GET /api/auth/me`
- `GET /api/dashboard`
- `POST /api/pipeline/runs` (returns `202 Accepted` with a run ID)
- `GET /api/pipeline/runs/{runId}` (poll status, stage, and results)
- `GET /api/leads`
- `GET /api/leads/{id}`
- `POST /api/leads/{id}/qualification` (owner-scoped requalification; optional qualification-context JSON body)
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
