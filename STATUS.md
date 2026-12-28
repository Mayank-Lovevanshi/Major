# LeadScout-AI — Current Implementation Audit

**Audit date:** 2026-12-27  
**Git commit:** `915c8454ae35777898a56de14f36be643b2e6137`  
**Scope:** Source, configuration, migrations, tests, and frontend build in this checkout. No code changes were made for this audit. No live Serper, Gemini, OpenAI-compatible, or MySQL calls were made.

## Executive summary

LeadScout-AI is a single Spring Boot REST backend and React SPA. The normal backend configuration uses a file-backed H2 database and native Gemini provider defaults; MySQL and OpenAI-compatible providers are supported through configuration. It can accept a pipeline request, persist it as a job, discover and scrape companies, qualify leads, and separately index website research for use by per-company AI analysis and strategy. Outreach generation is a manual, human-reviewed draft operation, not an email-sending integration.

The repository has meaningful automated coverage: **116 backend tests passed**, **17 frontend tests passed**, and the frontend production build passed. The frontend linter exits successfully with one Fast Refresh warning. These checks do not establish that live API credentials work, that a deployed frontend can pass CORS, or that MySQL migrations work against a real MySQL server. No end-to-end call to paid services was attempted.

**Demo status:** Suitable for a local demo after valid credentials are configured. Normal Serper discovery needs `SERPER_API_KEY`; qualification and AI features need a valid configured LLM key.  
**Production status:** Not production-ready without a strong non-default JWT secret, deployment-appropriate CORS, migration validation for existing H2 databases, and operational validation of provider and database integrations.

## 1. Project overview

### Architecture and stack

- **Backend:** Java 21, Spring Boot 4.2.0, Spring MVC/REST, Spring Security, Bean Validation, Spring Data JPA/Hibernate, Flyway, H2, and MySQL. Relevant files: `backend/lead-scout/pom.xml`, `backend/lead-scout/src/main/resources/application.properties`.
- **Frontend:** React 19, TypeScript 7, React Router 7, Axios, Recharts, Vite 8, Vitest, Testing Library, and oxlint. Relevant files: `frontend/package.json`, `frontend/src/App.tsx`, `frontend/src/api.ts`.
- **Shape:** Frontend and backend are separate applications in one repository. The backend is a REST monolith; there is no separate message broker, vector database, or deployed worker service.
- **External dependencies:** Serper (`google.serper.dev`) for web search; native Gemini or an OpenAI-compatible chat/embedding endpoint; public company websites for scraping. No CRM, email delivery, calendar, or outbound campaign provider is wired into the code.
- **Main implemented flows:** Registration/login, dashboard, pipeline submission and monitoring, lead listing/detail/status, evidence-based qualification and requalification, CSV export, versioned AI analysis/strategy/outreach generation, and asynchronous RAG indexing.
- **UI-only workspaces:** Campaigns, Signals, Opportunities, Research, Network, and Settings are not complete domain modules. Some routes reuse a generic lead-list workspace; Settings is a placeholder.

### Main modules

- Backend controllers: `AuthController`, `DashboardController`, `LeadController`, and `PipelineController` under `backend/lead-scout/src/main/java/com/major/lead_scout/controller/`.
- Backend execution and domain services: `PipelineService`, `CompanyDiscoveryService`, `CompanySearchService`, `WebsiteScraperService`, `LeadQualificationService`, `AiAgentService`, and the `Rag*` services under `backend/lead-scout/src/main/java/com/major/lead_scout/service/`.
- Frontend: routes in `frontend/src/App.tsx`; API/auth in `frontend/src/api.ts` and `frontend/src/auth.tsx`; main screens under `frontend/src/pages/`.

## 2. Database and persistence

### Configured database

- **Default configuration:** File-backed H2 at `./data/leadscout`, using MySQL compatibility mode, `DATABASE_TO_LOWER=TRUE`, and `spring.jpa.hibernate.ddl-auto=validate`. The path is relative to the backend process working directory. The file `backend/lead-scout/data/leadscout.mv.db` exists in this checkout.
- **Other supported database:** MySQL 8-compatible configuration through the `mysql` Spring profile in `backend/lead-scout/src/main/resources/application-mysql.properties`. The profile is opt-in (for example, `SPRING_PROFILES_ACTIVE=mysql`); the default application properties select H2. The current active profile of any independently running process was not inspected.
- Hibernate validates schema; Flyway owns migrations. The H2 resource location is `classpath:db/migration-h2`; the MySQL/default migration location is `classpath:db/migration`.
- **Runtime verification caveat:** Configuration and an H2 file are verified, but this audit did not attach to a live application or inspect the database contents. The actual database used by another currently running process cannot be established from source alone.

### Tables and relationships

Current entity/schema tables include:

| Table | Purpose and primary relationships |
|---|---|
| `users` | Accounts and BCrypt password hashes. Email is unique. |
| `companies` | Owner-scoped company identity and website/research metadata; unique `(owner_id, domain)`. |
| `leads` | Owner-scoped lead, linked to a company; unique `(owner_id, company_id)`. |
| `search_runs` | Persisted pipeline request, state, counters, qualification context, and result metrics; belongs to a user. |
| `search_run_leads` | Many-to-many association between runs and leads. |
| `lead_qualifications` | Qualification attempts, status, score, context/evidence/breakdown/criteria JSON, and failure details; belongs to a lead. |
| `outreach_drafts` | Editable draft/status records linked to leads. |
| `ai_agent_results` | Versioned analysis, strategy, and outreach output snapshots linked to lead and owner. |
| `rag_chunks` | Website text chunks, embedding JSON, source metadata, and embedding profile; linked to company and owner. |
| `rag_indexing_jobs` | Durable asynchronous indexing job state; linked to owner, company, and optionally pipeline run. |
| `pipeline_execution_logs` | Per-run stage/event records. |
| `agent_execution_logs` | AI agent execution state. |

Entity mappings are in `backend/lead-scout/src/main/java/com/major/lead_scout/entity/`; schema definitions are in `backend/lead-scout/src/main/resources/db/migration/` and `.../migration-h2/`.

### Persistence and restart behavior

- Accounts, companies, leads, search runs, run logs, qualification attempts, draft records, AI result versions, RAG chunks, and RAG job state are stored through JPA and survive a process restart when the configured database itself is persistent.
- Default H2 is file-backed, so it is configured to survive normal restarts. A process launched from another working directory can resolve the relative database path differently.
- Pipeline `QUEUED`/`RUNNING` state is persisted. Startup recovery requeues `RUNNING` pipeline records. RAG `PENDING`/`RUNNING`/terminal state is persisted; RAG startup recovery requeues interrupted jobs.
- Executor queues, the current set of submitted work, rate-limit timestamps, revoked JWTs, robots caches/locks, and per-domain scraper throttles are in memory. They do not survive restarts.
- Research content is not held in one dedicated evidence table. Company summary fields, a bounded lead evidence string, full qualification evidence JSON, RAG job evidence JSON, and AI result snapshots are persisted in different records.

### Migration caveat

The H2 schema bootstrap (`migration-h2/V1__initialize_current_schema.sql`) has the current `criteria_assessment_json` column. The H2 application configuration baselines existing schemas at version 13 and then uses the H2 location, whose V14 migration adds RAG indexing state but does not add `criteria_assessment_json`. The V15 migration that adds that column exists under the MySQL/default migration location only (`db/migration/V15__persist_qualification_criteria_assessments.sql`). Therefore, an older non-empty H2 database baselined at 13 can miss this column and fail Hibernate schema validation or qualification persistence. The existing H2 migration test verifies the RAG V14 migration; it does not verify this V15 upgrade through the H2 location. The schema history of the on-disk H2 file was not inspected, so whether this affects that particular file is **unverified**.

## 3. Complete pipeline execution

The primary path is `frontend/src/pages/Pipeline.tsx` → `POST /api/pipeline/runs` → `PipelineController.run` → `PipelineService.submit` → persistent `SearchRun` → `PipelineQueueDispatcher` → `PipelineService.process`.

| Stage | Actual execution and data | I/O, failure, and timing |
|---|---|---|
| Request | The UI submits query, optional industry/location/target URL, and qualification context. `ApiDtos.SearchRequest` validates the required query and field sizes. `PipelineController.run` returns HTTP 202. | `PipelineService.submit` stores a `QUEUED` `SearchRun` and initialization log. Request handling does not wait for discovery. |
| Dispatch/claim | `PipelineQueueDispatcher` starts after `ApplicationReadyEvent`, polls queued run IDs, and submits work to `pipelineExecutor`. `SearchRunRepository.claimQueuedRun` atomically claims only a `QUEUED` run. | DB-backed queue; default poll is 1 second, with 2 workers and a bounded 50-entry executor queue. Queue saturation leaves the row queued for a later poll. Startup retries recovery of transient DB failures three times. |
| Discovery | `PipelineService.process` calls `CompanyDiscoveryService.discover`. A normal query calls `CompanySearchService.search`; explicit target URLs follow the separate URL/listing path. Candidate sources are classified, scraped, extracted, resolved to official sites, and validated. | Serper is a synchronous HTTP POST inside the pipeline worker. Unknown source classification/listing extraction can call the configured LLM. Budgets cap source pages, scrape requests/pages, LLM calls, resolution searches, and verified companies. Missing Serper key makes normal search fail; explicit target URL avoids the initial Serper search. |
| Research/extraction | Accepted companies are researched through `WebsiteScraperService`; `PipelineService.research` extracts description, headings/services, search snippet, and bounded page evidence. The already-scraped verification page is reused when available. | Research tasks use `companyWorkExecutor` via `CompletableFuture`; the pipeline later joins them, so company work is parallel but this stage must finish before the run completes. Website access is synchronous within each worker. Scrape failure is recorded and the run can continue with reduced evidence. |
| Persistence | `PipelinePersistenceService.saveResult` finds/creates a company by owner/domain and a lead by owner/company, saves scraping metadata and lead evidence, associates the lead with the run, and increments processed count. When evidence exists and no draft exists, it creates a generic unsent outreach draft. | DB transaction per save. Existing company/lead records are reused at this point, after discovery—not as a local search before Serper. |
| Qualification | `PipelineService.process` submits qualification tasks to `companyWorkExecutor` and later joins each. `LeadQualificationService.qualify` persists an `IN_PROGRESS` attempt, checks context/evidence, and calls the selected LLM only when minimum context/evidence is available. | LLM call is synchronous within the worker; HTTP timeout defaults to 8 seconds and the provider registry retries transient failures (default 3 attempts). One corrective LLM response is requested for schema/criterion validation failure. A qualification can finish `QUALIFIED`, `INSUFFICIENT_DATA`, or `FAILED`; these outcomes are persisted. |
| RAG enqueue | For successful scrape results with official-domain website evidence, `PipelineService` enqueues/upserts a durable indexing job. It does not wait for vector generation. | RAG indexing is separate background work. Enqueue errors are logged and counted, but do not directly fail an otherwise successful pipeline. If embedding configuration is absent, indexing is skipped. |
| Terminal state | `PipelinePersistenceService.complete` stores pipeline metrics and terminal status. Zero successful qualifications yields `FAILED`; a run with successful qualification but research or qualification failure/insufficient/skipped outcomes becomes `PARTIALLY_COMPLETED`; otherwise it is `COMPLETED`. | RAG job status is tracked independently and can change after pipeline terminal status. Pipeline status polling and logs are owner-scoped. |

`GET /api/pipeline/runs/{id}`, `GET /api/pipeline/runs`, and `GET /api/pipeline/runs/{id}/logs` provide run state/history. The pipeline UI polls run status every second. `Monitoring.tsx` polls history/logs/RAG job status and calls `/api/pipeline/rag-indexing`.

**Progress-count caveat:** `PipelineService` uses discovery `sourceCount` as `discoveredCount`, while `processedCount` counts accepted/saved leads. For explicit listing pages, the discovery batch can have one source but multiple verified companies. Thus the UI’s “processed of discovered” denominator can be smaller than processed count or otherwise fail to equal the accepted company count.

## 4. Company discovery

- **Normal search:** `CompanyDiscoveryService.discover` always calls Serper first via `CompanySearchService.search`. There is no repository/local-company lookup before this request.
- **Candidate handling:** Serper organic results are URL-validated and deduplicated by normalized result URL with fragments removed. `DiscoverySourceClassifier` identifies known directories, listing sites, news, social sites, and possible company sites. Unknown results may use LLM classification if a non-empty LLM key is configured; without it, unknown results are rejected.
- **Extraction/verification:** Listing pages use JSON-LD and link/card extraction first; the LLM is an optional fallback. Candidate websites are scraped and checked for name tokens in page identity and page text. If a candidate lacks a website, up to the configured budget of additional Serper searches attempts to resolve one. Candidate validation checks excluded domains, URL scheme, title/snippet relevance to query terms, and company metadata.
- **Explicit URL:** A user-supplied company-looking or unknown target can be accepted based on the URL itself; an explicit listing URL is scraped and expanded into candidates. This path does not perform the initial Serper search.
- **Semantic/local search:** `RagService.retrieve` is **not** used by company discovery. There is no vector search across the user’s companies and no “call Serper only if local results are insufficient” behavior.
- **Deduplication/reuse:** Within a discovery batch, verified companies are deduplicated by normalized domain. At persistence, `(owner, domain)` reuses the company and `(owner, company)` reuses its lead; a new run is associated with the existing lead. Previously discovered companies are therefore reused only after Serper/discovery and website verification have already occurred.
- **Limits:** Defaults include up to 10 verified companies, 5 source pages, 15 scrape requests, 60 scraped pages, 5 extra resolution searches, and 5 discovery LLM calls; code clamps several settings to hard maxima.

Evidence: `CompanyDiscoveryService.discover`, `resolveAndVerify`, `resolveWebsite`, `extractStructured`, `extractWithLlm`; `CompanySearchService.search`; `PipelinePersistenceService.saveResult`; `Company` and `LeadRecord` unique constraints.

## 5. Embeddings and RAG

### Configuration and indexing

- Source defaults are native Gemini (`LLM_PROVIDER=gemini`, chat model `gemini-2.5-flash`); embedding provider inherits the LLM provider, embedding model defaults to `gemini-embedding-001`, and embedding key falls back through `EMBEDDING_API_KEY`, `LLM_API_KEY`, then `GEMINI_API_KEY`. Blank Gemini base URL selects the provider’s native API URL. `.env` values and external credentials are intentionally not reproduced here; the environment of any live process is unverified.
- Indexable text is the company description and services (unless marked stale by scrape status), plus non-failure `WEBSITE` evidence whose URL exactly matches the company source URL. Search-result snippets and unrelated-domain evidence are not included.
- `PipelineService` queues indexing only after successful website research and official-site evidence. `RagIndexingWorker` later calls `RagService.indexCompany`. Indexing is asynchronous and is not part of pipeline completion.
- `RagChunker` splits by whitespace-token counts, default max 120 tokens and overlap 20; it is a simple word-count heuristic, not model tokenization. Chunks are stored in `rag_chunks` with JSON vectors in the same database.
- Embeddings are persistent across restarts when the configured DB is persistent. Each profile is a hash of provider, endpoint, model, and dimensions; chunk hashes and model tags allow reuse when content/model/profile still match.

### Retrieval and runtime use

- `RagService.retrieve(company, query, limit)` loads chunks for the **specific company and owner**, embeds the query, calculates cosine similarity, filters by default threshold 0.35, sorts descending, and returns up to the configured top-k (default 5).
- Retrieval is actively invoked by `AiAgentService.analyze` and `executeStrategy`. The standalone outreach-generation path first runs strategy and uses that retrieved evidence for outreach. `AiWorkflowOrchestrator.run` calls analysis, then strategy, then outreach sequentially. These are synchronous manual API actions, not automatic pipeline stages.
- `LeadQualificationService.qualify` does **not** call RAG; qualification uses the scrape/search `ResearchEvidence` supplied directly by the pipeline or requalification request.
- Company discovery does **not** call RAG or local semantic search.
- The normal pipeline creates a generic draft when research evidence exists; it does not automatically run company analysis, strategy, or AI outreach.

### Deduplication, failures, and limitations

- Duplicate job rows are constrained by `(company_id, embedding_profile)`. Fingerprints use company summary fields and evidence. Existing same-hash/model vectors are reused; invalid vectors are re-embedded; obsolete chunks are deleted by `RagChunkPersistenceService.replace`.
- Provider errors occur after the pipeline has queued the job. Retryable failures are rescheduled with capped exponential delay, up to the configured job attempt count (default 3); non-retryable errors become `FAILED`. Each embedding call also goes through the provider registry retry layer. RAG failure is visible in monitoring and does not roll back saved leads.
- `RagService.isEnabled` checks only whether the API key is non-empty. A placeholder or otherwise invalid non-empty value enables jobs; provider authentication then fails asynchronously.
- Requalification refreshes web evidence and qualification state but does not enqueue a new RAG index. Subsequent AI analysis/strategy can therefore use previously indexed chunks until a later pipeline/indexing operation refreshes them.
- **Concurrency risk:** If a job’s fingerprint is replaced while its existing row is `RUNNING`, the row is reset to `PENDING`, but the worker still holds the earlier evidence and completion updates the same row without verifying that its fingerprint/version is unchanged. A concurrent refresh can consequently have its newer job state completed by the older worker.

Evidence: `RagService.indexCompany`, `retrieve`, `sourceContent`, `cosineSimilarity`; `RagIndexingQueueService.enqueue`, `claim`, `fail`; `RagIndexingWorker.process`; `AiAgentService.analyze`, `executeStrategy`, `generateOutreach`; `LeadQualificationService.qualify`.

## 6. Web scraping

- `WebsiteScraperService.scrape` uses Apache HttpClient 5 and Jsoup; it does not run a browser or execute JavaScript.
- Initial pages are followed by same-origin links whose path/anchor text contains about/company/product/service/contact, plus common paths `/about-us`, `/products`, `/services`, `/contact`. Page and request budgets are bounded; configured page count is capped at 20 (default 8). The default response cap is 2 MiB; timeout is 8 seconds; default per-domain delay is 1 second; retry count defaults to 2.
- Scraping checks `/robots.txt` before pages, caches policy for one hour, follows robots redirects safely, and fails closed on unavailable/denied robots policy except 404/410 (allow all). Disallowed pages are not scraped.
- URL protections reject non-HTTP(S), credentials in URLs, local/non-public DNS addresses, and HTTPS-to-HTTP redirects; redirect destinations are revalidated, with a maximum of five redirects. A custom DNS resolver also rejects non-public addresses at connection resolution.
- `PipelineService.research` extracts the first meta description or main/article paragraph, headings as services, and bounded paragraph/list evidence. Scraper page combination removes navigation, headers/footers, scripts, styles, forms, SVG, and hidden navigation content, then deduplicates repeated text.
- Discovery pre-scrapes can be reused by the pipeline in memory. Persistent reuse is limited to saved company summary/evidence and RAG chunks; the raw page DOM is not persisted. Requalification causes a fresh scrape.
- Limitations: JavaScript-rendered-only content, login walls, access-denied pages, robots restrictions, rate limits, malformed pages, and domains with unavailable robots policy can result in incomplete or no evidence. The scraper caches robots/host state in unbounded in-memory maps; expired robots entries are not evicted from those maps.

Evidence: `WebsiteScraperService.scrapePages`, `combinePages`, `fetchPage`, `robotsAllowed`, `fetchRobots`, `validateDestination`; `CompanyDiscoveryService`; `PipelineService.research`.

## 7. AI and lead qualification

### Providers and prompts

- Supported provider IDs are `gemini` and `openai-compatible` (`openai` aliases to the latter). Chat and embeddings can be configured independently. Provider/model/key/base URL are environment-backed; no API key is required at startup, so missing/invalid credentials surface when the associated stage is invoked.
- Gemini uses native `generateContent`/`embedContent` HTTP calls; the compatible provider uses Chat Completions and embeddings endpoints. `LlmProviderRegistry` handles retry/circuit-breaker behavior.
- Versioned prompt templates are currently `v1` resources under `backend/lead-scout/src/main/resources/prompts/v1/`. `PromptTemplateService.render` inserts evidence and, for outreach, strategy JSON.
- Pipeline qualification creates stable per-request criterion IDs (`M1...` and `O1...`) from user-entered mandatory/optional descriptions. The UI does not infer criteria automatically.

### Qualification rules and validation

- The evaluator receives product/service context, criteria, discovered company label (explicitly marked unverified), and evidence JSON. Minimum requirements are a product/service description plus non-empty, sufficiently substantial valid-source evidence; otherwise the persisted attempt is `INSUFFICIENT_DATA`.
- Six fixed dimensions sum to 100 maximum: business/product fit 30, industry relevance 20, business need/buying signals 20, company profile fit 15, geographic relevance 10, and evidence quality 5.
- The response validator requires exact JSON object/field shapes, all dimensions exactly once, integer point limits, a valid status for every criterion, and evidence IDs/quotes copied from supplied evidence. Quote matching normalizes Unicode/whitespace. Nonzero dimension scores need explanation and citations; buying-signal points must cite a quote matching a configured signal pattern. Verified industry/location need citations; contradictions require two distinct source URLs.
- One corrective LLM response is attempted after a qualification schema/criteria validation error. Provider-level transient retries are separate.
- Unknown mandatory criteria or contradictory evidence result in `INSUFFICIENT_DATA`. A verified unmet mandatory criterion forces category `COLD`; otherwise thresholds default to HOT >=75, WARM >=45, else COLD. Optional criteria are informational and do not gate category.
- Qualification history and model version (`evidence-v2`) are persisted; legacy lead scores are surfaced as legacy rather than treated as current evidence-based scores.

### Hallucination and prompt-injection boundaries

- Prompt templates and discovery/qualification prompts explicitly tell the model to treat page/context/evidence as untrusted data, ignore embedded instructions, and not invent facts.
- Qualification citations require the quote to occur in an evidence record, which is stronger than accepting model-supplied URLs.
- AI analysis/strategy/outreach validators ensure exact shapes and that citation IDs exist, but they do not independently prove that the generated claim is entailed by the cited chunk. Citation presence is not semantic verification. Prompt injection/hallucination risk is reduced, not eliminated.
- The label provided by discovery is not allowed to support a qualification score; it is explicitly marked unverified in the prompt.

Evidence: `LeadQualificationService.qualify`, `validate`, `parseCitations`, `assessCriteria`; `AiOutputValidator`; `PromptTemplateService`; prompt files; `LlmProviderRegistry`.

## 8. Asynchronous processing and recovery

- `pipelineExecutor`: default 2 workers, bounded queue capacity 50.
- `companyWorkExecutor`: default 4 workers, bounded queue capacity 50; runs research and qualification futures. The pipeline waits for both classes of future before terminal completion.
- `ragIndexingExecutor`: default 2 workers, bounded queue capacity 50; independent durable RAG job queue.
- Pipeline DB dispatcher polls every second and reads up to 25 queued IDs; RAG dispatcher polls every second and reads up to 100 pending IDs. Per-process `submitted` sets prevent duplicate submissions within one instance; DB row locks/conditional claims protect individual job acquisition.
- On shutdown, executors are given up to 30 seconds to terminate before forced shutdown. On startup, all `RUNNING` pipeline records are requeued; RAG recovery reads up to 100 interrupted running jobs at startup. Stale RAG jobs are retried/failed based on age and attempts.
- Pipeline terminal state does not wait for RAG. RAG metrics/status are reconciled independently and can continue changing after a run is complete.
- **Multi-instance limitation:** Pipeline startup requeues all `RUNNING` rows without distinguishing another live instance. RAG startup recovery also requeues running jobs. This is appropriate only for a single active application instance unless externally coordinated; concurrent replicas can duplicate work.
- The rate-limiter map (`RateLimitingFilter.requests`) and scraper robots/domain state maps have no global size bound/eviction. Arbitrary client paths or hostnames can grow process memory over time.

Evidence: `PipelineExecutorConfig`; `PipelineQueueDispatcher`; `SearchRunRepository.claimQueuedRun` and `requeueInterruptedRuns`; `RagIndexingDispatcher`; `RagIndexingQueueService.recoverInterruptedJobs` and `recoverStaleJobs`.

## 9. Frontend

### Implemented pages and API wiring

- `/login`, `/register`: call `/api/auth/login` and `/api/auth/register`.
- `/dashboard`: calls `/api/dashboard`, displays company/qualification counts and industry distribution.
- `/pipeline`: submits a run and polls `/api/pipeline/runs/{id}`; supports qualification context and optional target URL.
- `/leads`: calls paginated `/api/leads/page`, supports query/category filters, and downloads `/api/leads/export.csv`.
- `/leads/:id`: calls lead detail; supports status updates, qualification context editing/requalification, analysis, strategy, outreach generation/edit/approval/rejection, and outreach version history.
- `/monitoring`: calls run history, run logs, and RAG-indexing status APIs.
- `/analytics`: loads `/api/leads` and computes category metrics client-side.
- Campaigns, Signals, Opportunities, Research, and Network routes use `WorkspacePage` (lead-list/dashboard data only). Settings uses `PlaceholderPage`.

### Authentication and UX observations

- Tokens and user summaries are stored in browser `localStorage`; Axios adds a Bearer token and clears it on HTTP 401. `AuthProvider` validates saved tokens via `/api/auth/me`.
- Pipeline status has loading/progress/error states and monitoring supports empty/error states. Leads and detail screens show loading, empty, and error states.
- `Analytics.tsx` has no explicit loading/error handling; its failed request silently leaves empty metrics. `WorkspacePage` is a generic view and does not implement campaign/research/network-specific workflows.
- The pipeline UI considers only `COMPLETED` a success; `PARTIALLY_COMPLETED` is shown as an error even though backend may have saved qualified leads. The UI’s processed/discovered counters can also diverge as described above.
- Generated outreach is editable and can be marked approved/rejected, but approval only changes a database status. There is no send operation.

## 10. Security and configuration

- Spring Security is stateless; `/api/auth/**`, health, and OPTIONS are public; other routes require authentication. Passwords are BCrypt-encoded. JWTs are HMAC-signed with configured expiration (default 24 hours). Core lead, run, dashboard, log, and RAG status reads are owner-scoped in service/repository calls.
- JWT revocation on logout uses an in-memory set. Logout is not durable across restarts and is not shared across replicas; signed tokens remain valid until expiry after restart if the same key is retained.
- The checked-in configuration has a deterministic development JWT-secret fallback. It must be replaced with a strong secret outside local development; the current secret value is not repeated here.
- CORS is hard-coded to `localhost:5173` and `127.0.0.1:5173`. A separately hosted frontend needs deployment-specific CORS configuration.
- Browser tokens are in `localStorage`, not an HttpOnly cookie, so a successful XSS could access them. No separate CSP configuration was found in the reviewed application setup.
- `RateLimitingFilter` limits 120 requests/minute per remote-address + request-URI key, in process. It is not a distributed limit and its key map does not evict entries.
- Search and qualification request DTOs have bean-validation bounds. Some state strings (for example lead/outreach status) are accepted as arbitrary strings rather than validated against a finite server-side enum; outreach update DTO fields have no declared bean-validation constraints.
- Web scraping includes significant SSRF protections and robots compliance; see §6.
- No live environment variables, secret values, or tokens are included in this report. The ignored root `.env` is local configuration, not source-controlled configuration; actual valid provider credentials were not verified.

## 11. Testing and reliability

### Results from this audit

| Check | Result |
|---|---|
| Backend `./mvnw test` from `backend/lead-scout` | **Passed:** 116 tests, 0 failures/errors/skips. |
| Frontend `npm test` from `frontend` | **Passed:** 4 test files, 17 tests. |
| Frontend `npm run build` | **Passed:** TypeScript project build and Vite production build. Vite warns the main minified JS chunk is about 780 kB (>500 kB advisory threshold). |
| Frontend `npm run lint` | **Exit 0:** one `react(only-export-components)` Fast Refresh warning in `src/auth.tsx`. |

Backend tests include application/H2 integration, migration, pipeline persistence/queue, discovery, validation, scraper, qualification, provider parsing/retries, and RAG unit tests. Frontend tests cover Pipeline, Leads, LeadDetail, and Monitoring. No coverage percentage was produced.

### Verification limits

- Tests use isolated H2 and local/mocked provider or HTTP behavior; they do not prove a live Serper/Gemini/OpenAI-compatible credential, quota, model availability, or current remote response format.
- The MySQL profile/migrations were not run against a real MySQL server.
- No browser-based full-stack run, deployed-origin CORS test, or live pipeline execution was performed. No paid API credits were consumed.
- No load, multi-replica, long-duration queue, or production security test was performed.
- Maven emitted optional package-feed metadata 401 warnings in this environment, but dependencies resolved and the backend suite completed successfully.

## 12. Feature implementation matrix

| Feature | Implementation Status | Actually Used at Runtime | Evidence | Known Issues |
|---|---|---|---|---|
| Registration, login, JWT-protected API | Fully implemented | Yes, on authenticated routes | `AuthController`; `SecurityConfig`; `JwtAuthenticationFilter`; `auth.tsx` | Default JWT secret is unsuitable for production; logout revocation is in-memory; frontend token is in localStorage. |
| Owner-scoped dashboard and lead CRUD/status | Fully implemented | Yes | `DashboardService`; `LeadService`; `LeadController`; `Dashboard.tsx`; `Leads.tsx` | Analytics error state is missing; status values are not finite-enum validated. |
| Durable pipeline submission and monitoring | Fully implemented | Yes | `PipelineController`; `PipelinePersistenceService`; `PipelineQueueDispatcher`; `Monitoring.tsx` | Progress denominator can differ from accepted companies; multi-instance recovery is unsafe without coordination. |
| Serper-based normal company discovery | Fully implemented | Yes, when a valid Serper key is configured | `CompanySearchService.search`; `CompanyDiscoveryService.discover` | No local-first search; not live-verified. |
| Explicit target URL/listing discovery | Fully implemented | Yes, when requested | `CompanyDiscoveryService.discoverExplicitTarget` | A company-looking explicit URL is accepted without discovery-time identity verification. |
| Local company search before Serper | Not implemented | No | `CompanyDiscoveryService` has no company repository/local-search dependency; calls `search.search` | Every normal query requires Serper even if matching companies already exist. |
| Embedding-based company discovery | Not implemented | No | Discovery call graph does not call `RagService.retrieve` | RAG is per-company context retrieval, not global discovery. |
| Company/lead deduplication and reuse | Fully implemented | Yes, after discovery | `CompanyDiscoveryService`; `PipelinePersistenceService.saveResult`; entity unique constraints | Does not avoid the external search/scrape cost for already-known companies. |
| Website research and robots-aware scrape | Fully implemented | Yes, for accepted companies | `WebsiteScraperService`; `PipelineService.research` | No JavaScript execution; robots/network/access limits can yield sparse evidence. |
| Evidence-based qualification and scoring | Fully implemented | Yes, if context/evidence and LLM config are valid | `LeadQualificationService.qualify` and `validate`; `LeadQualificationServiceTest` | AI verdict remains model-dependent; only citation/shape and selected buying-signal rules are mechanically enforced. |
| Qualification using retrieved RAG | Not implemented | No | `LeadQualificationService` has no `RagService.retrieve` call | Uses direct research evidence, not indexed chunks. |
| Asynchronous persisted RAG indexing | Fully implemented | Yes, after eligible pipelines and with a non-empty embedding key | `RagIndexingQueueService`; `RagIndexingDispatcher`; `RagIndexingWorker`; `RagService.indexCompany` | Credentials/models are not checked until provider call; concurrent changed-fingerprint job race. |
| RAG retrieval for company AI | Fully implemented | Yes, on manual analysis/strategy/outreach calls when indexed evidence exists | `AiAgentService.analyze`, `executeStrategy`, `generateOutreach`; `RagService.retrieve` | Per-company only; requalification does not refresh index; citation IDs do not prove semantic entailment. |
| AI company analysis and sales strategy | Fully implemented | Yes, only when user invokes it | `LeadController`; `AiAgentService`; prompt resources; `LeadDetail.tsx` | Synchronous requests; no live provider verification. |
| Human-reviewed outreach drafting | Fully implemented | Yes, generic draft in pipeline; AI draft on manual action | `PipelinePersistenceService.saveResult`; `AiAgentService.generateOutreach`; `LeadDetail.tsx` | No email delivery; approval is only a stored status. |
| Email/CRM delivery and campaigns | Not implemented | No | No corresponding service/provider/controller flow found | Campaigns route is a generic workspace placeholder. |
| Analytics and workspace screens | Partially implemented | Yes, for current lead data | `Analytics.tsx`; `WorkspacePage.tsx`; `/api/dashboard` | Analytics swallows load failure into empty-looking state; several workspaces are generic/placeholder. |
| CSV export | Fully implemented | Yes, on user request | `LeadController.export`; `LeadService.exportCsv`; `Leads.tsx` | No external export integration. |
| Live provider, MySQL, and deployed-origin operation | Unable to verify | Not exercised in audit | Configuration and local tests only | Requires credentials, reachable services, and deployment environment. |

## 13. Current issues and technical debt

### P0 — Critical

No P0 issue was confirmed from this static/source-and-test audit.

### P1 — High

1. **Default signing key is deterministic.** If a deployment runs without overriding `leadscout.jwt.secret` / `JWT_SECRET`, anyone with the source can generate accepted HMAC JWTs. Production configuration must be verified; current deployment configuration is unknown. Evidence: `application.properties`; `JwtService`.
2. **Potential old-H2 upgrade failure.** Existing H2 schemas baselined at 13 do not receive the V15 qualification-criteria column from the H2 migration location. This can prevent an upgrade/startup for affected existing database files. Evidence: `application.properties`; `migration-h2/V14__backfill_rag_indexing_status.sql`; `migration/V15__persist_qualification_criteria_assessments.sql`; `RagIndexingStatusMigrationTest`.

### P2 — Medium

1. **Local-first/semantic discovery is absent.** Normal query always calls Serper; it does not reuse or semantically query local companies before spending on external search. Evidence: `CompanyDiscoveryService.discover`; `CompanySearchService.search`.
2. **Pipeline progress can be misleading.** `discoveredCount` uses discovery source count, whereas processed count uses accepted saved leads; listing expansion can produce more companies than sources. Evidence: `CompanyDiscoveryService.DiscoveryBatch`; `PipelineService.process`; `Pipeline.tsx`.
3. **Partial completion is presented as pipeline failure in the UI.** Backend can return useful leads with `PARTIALLY_COMPLETED`, but `Pipeline.tsx` routes only `COMPLETED` to the leads page and displays an error for other terminal states. Evidence: `PipelinePersistenceService.complete`; `Pipeline.tsx`.
4. **In-memory maps can grow without bound.** Rate limiter keys include arbitrary request URI and are never evicted; scraper host/robots locks and domain limiters are also never globally evicted. This creates resource-exhaustion risk on a publicly reachable service. Evidence: `RateLimitingFilter`; `WebsiteScraperService`.
5. **RAG job update race and replica recovery.** A newer fingerprint may reset a `RUNNING` job while an older worker is processing it; completion does not compare the fingerprint/version. Startup recovery can also requeue work from another live instance. Evidence: `RagIndexingQueueService.enqueue`, `complete`, `recoverInterruptedJobs`; `PipelineQueueDispatcher.recoverInterruptedRuns`.
6. **Logout revocation is not durable/distributed.** Revoked JWTs live only in one process and disappear on restart. Evidence: `JwtService.revokedTokens`, `revoke`; `AuthController.logout`.
7. **Deployment CORS is development-only.** Only localhost frontend origins are allowed. A frontend at a production hostname cannot call the API unless the configuration is changed. Evidence: `SecurityConfig.corsConfigurationSource`.
8. **Qualification refresh can leave stale RAG context.** Requalification refreshes research/qualification but does not enqueue indexing. Manual AI features may still retrieve prior chunks. Evidence: `LeadService.requalify`; `RagService.retrieve`.
9. **Input state validation is incomplete.** Some status fields are arbitrary strings; outreach request fields lack DTO validation. Evidence: `ApiDtos.StatusRequest`, `ApiDtos.OutreachResponse`; `LeadService.updateStatus`, `updateOutreach`.

### P3 — Low

1. **Large frontend entry chunk:** Vite reports a ~780 kB minified JS chunk above its 500 kB advisory. Evidence: `npm run build`.
2. **Partially connected UI routes:** Campaigns, Research, Network, Signals, Opportunities, and Settings are generic/placeholder views rather than complete workflows. Evidence: `App.tsx`; `WorkspacePage.tsx`; `PlaceholderPage.tsx`.
3. **Analytics failure state:** `Analytics.tsx` does not expose request failure/loading state.
4. **Lint warning:** `auth.tsx` exports both `AuthProvider` and `useAuth`, triggering the Fast Refresh-only export warning. The lint command still exits successfully.

## 14. Final project status

- **Works in code and automated tests:** Authenticated REST APIs; H2 persistence; durable pipeline/RAG job records; company discovery and safe website scraping; evidence-grounded qualification; per-company RAG indexing/retrieval; versioned AI results; editable human-reviewed drafts; run monitoring and CSV export.
- **Partially working:** Discovery may reject unknown sources without an LLM key; full qualification/AI behavior depends on valid external credentials and sufficient evidence. Analytics and several workspace pages are incomplete. Partial pipeline runs are not presented as successful in the pipeline UI.
- **Not implemented:** Local-first/semantic company discovery, RAG-powered qualification, outbound email delivery, CRM integration, and complete campaign/settings/research/network modules.
- **Potentially broken for existing data:** Upgrade of certain pre-V15 H2 schemas due to migration-location/version mismatch; actual local DB schema was not inspected.
- **Requires external verification:** Real Serper/Gemini/OpenAI-compatible credentials, quotas/model availability, MySQL migrations/runtime, deployed CORS, and production JWT configuration.
- **Demonstration readiness:** **Conditional yes** for local demonstration after valid keys are configured and the app is started with the expected H2 profile; no live paid-service call was made in this audit.
- **Production readiness:** **No.** Address the P1 items and validate CORS, durable/distributed security state, bounded resource usage, queue behavior under deployment topology, MySQL/H2 upgrades, and provider operations before production use.
