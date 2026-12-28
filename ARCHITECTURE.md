# LeadScout-AI Architecture

> Source-based architecture reference for the repository as inspected on 2026-12-27. This document describes the current working-tree implementation, not an intended or proposed target design. No application source was changed to produce it.

## 1. Scope, evidence, and status terms

The analysis follows the current Java and TypeScript source, Spring configuration, Flyway migrations, frontend routes, and available project documentation. Main source roots are `backend/lead-scout/src/main/java` and `frontend/src`; generated `target/`, `dist/`, `node_modules/`, local database files, and Git backup data are not implementation sources.

Status labels used below:

- **Implemented** — the code path exists and can be followed statically.
- **Implemented, configured externally** — source exists, but useful execution depends on credentials, database, or provider availability.
- **Partial** — only the described subset exists; don't infer the rest from route names or UI labels.
- **Missing** — no implementation was found in the analyzed source.
- **Unused / not on the active path** — source or a UI branch exists but is not reached from the current application entry points.

Static analysis cannot verify the live credentials, real-provider response compatibility, remote robots policy, production CORS, MySQL schema validation against a real server, or deployed runtime configuration. Those are explicitly marked as unverified rather than assumed.

## 2. System overview

LeadScout-AI is a multi-user B2B lead discovery and research workspace. An authenticated user submits a query, optional industry/location discovery filters, an optional explicit company/listing URL, and a qualification context. The backend persists a run, discovers and verifies candidate companies, scrapes public pages, stores company and lead records, performs evidence-based qualification, and may enqueue asynchronous RAG indexing. The user can then inspect leads, requalify them, generate cited analysis/strategy/outreach drafts, and approve or reject drafts in the UI.

The runtime is a **full-stack client/server application implemented as a modular monolith**, not a service mesh or microservice system:

- The React SPA is served separately from the Spring Boot HTTP API.
- The backend is one Spring Boot process with controller/service/repository/entity layers.
- Pipeline and embedding work use bounded in-process thread pools, with durable work state in the relational database and scheduled pollers. There is no message broker.
- LLM and embedding providers are selected through a backend interface; Serper is a separate discovery integration.
- RAG vectors are stored in relational rows as JSON arrays and searched in JVM memory. There is no external vector database or database-native vector index.

### Technology stack

| Area | Technology in the repository | Responsibility |
|---|---|---|
| Backend runtime | Java 21; Spring Boot 4.2.0; Maven Wrapper 3.3.4 / Maven 3.10.2 | Application lifecycle, dependency injection, HTTP API, configuration |
| HTTP/API | Spring MVC (`spring-boot-starter-web`) | JSON REST endpoints and request mapping |
| Persistence | Spring Data JPA / Hibernate; PostgreSQL default, legacy MySQL profile; Flyway; H2 test scope only | Relational storage, repository access, versioned schema migration |
| Security | Spring Security, JJWT 0.12.6, BCrypt | Stateless bearer-token authentication and password hashing |
| Scraping / HTTP | Apache HttpClient 5, Jsoup, Java `HttpClient` | Public-site retrieval/parsing, Serper and model-provider HTTP calls |
| AI JSON | Jackson (including `tools.jackson` APIs in provider/service source) | Request/response JSON and structured-output validation |
| Backend observability | SLF4J structured key-value logging, Spring Actuator | Request and pipeline event logs; health/info endpoints |
| Frontend | React 19.3.1, TypeScript `~7.0.2`, Vite 8.4.0 | Single-page UI and development/build toolchain |
| Frontend routing/API | React Router 7.18.7, Axios 1.22.0 | Client routes and HTTP calls to `/api` |
| UI/charting | Recharts 3.11.3, Lucide React 1.88.0, CSS | Dashboard visualizations, icons and styling |
| Tests/lint | Spring Boot Test; Vitest 5.1.2, Testing Library, Oxlint 1.94.0 | Backend and focused frontend tests; linting |

The backend dependency versions managed by the Spring Boot parent are not repeated in `pom.xml`; the parent is the version authority. Direct explicitly versioned Java dependencies include JJWT 0.12.6 and Jsoup 1.18.3. The frontend manifest uses semver ranges. The root README says Node.js 22+, but `frontend/package.json` does not declare an `engines` constraint.

### High-level architecture

```mermaid
flowchart LR
    Browser["Browser: React SPA<br/>React Router + AuthContext"]
    API["Spring Boot REST API<br/>controllers → services"]
    DB[("Relational DB<br/>PostgreSQL default")]
    PQ["Pipeline DB queue<br/>SearchRun status"]
    RW["Pipeline worker pool"]
    RQ["RAG DB queue<br/>RagIndexingJob"]
    RG["RAG worker pool"]
    SERPER["Serper Search API"]
    WEB["Public company websites<br/>robots.txt + HTML"]
    LLM["Configured chat provider<br/>Gemini or OpenAI-compatible"]
    EMB["Configured embedding provider<br/>Gemini or OpenAI-compatible"]
    FONTS["Google Fonts CDN"]

    Browser -->|"Bearer JWT / JSON"| API
    Browser -->|"CSS fonts"| FONTS
    API --> DB
    API -->|"persist QUEUED run"| PQ
    PQ --> RW
    RW --> DB
    RW --> SERPER
    RW --> WEB
    RW --> LLM
    RW -->|"enqueue after persistence"| RQ
    RQ --> RG
    RG --> EMB
    RG --> DB
    API -->|"AI lead actions"| LLM
    API -->|"RAG retrieval"| DB
```

## 3. Backend architecture

### Package structure and dependency direction

All backend packages are under `com.major.lead_scout`. Spring component scanning starts at `LeadScoutApplication`.

| Package / source area | Responsibilities and representative code |
|---|---|
| `LeadScoutApplication.java` | `main` entry point; `SpringApplication.run` |
| `config/` | `PipelineExecutorConfig` creates three bounded executors and enables scheduling; `StructuredRequestLoggingFilter` adds request IDs and logs request completion |
| `controller/` | HTTP boundary: `AuthController`, `DashboardController`, `LeadController`, `PipelineController` |
| `dto/` | `ApiDtos` request/response records and Jakarta validation annotations |
| `entity/` | JPA records: user, company, lead, pipeline run, qualification, RAG, AI, outreach and log persistence |
| `exception/` | `ApiExceptionHandler` maps validation and runtime exceptions to HTTP responses |
| `repository/` | Spring Data JPA interfaces, derived queries, entity graphs, pessimistic locks, and the atomic pipeline claim update |
| `security/` | `SecurityConfig`, `JwtAuthenticationFilter`, `JwtService`, and in-memory `RateLimitingFilter` |
| `service/` | Business workflows: discovery, scraping, pipeline processing, qualification, AI, RAG, dashboard and persistence |
| `service/llm/` | `LlmProvider`, provider adapters, registry, retries and provider-level circuit breakers |
| `src/main/resources/db/migration-postgresql/` | PostgreSQL current-schema baseline |
| `src/main/resources/db/migration/` | Historical MySQL Flyway SQL migrations V1–V15 and Java V14; retained unchanged |
| `src/main/resources/db/migration-h2/` | H2 baseline and migration fixtures used by tests only |
| `src/main/resources/prompts/v1/` | Versioned system/user prompt pairs for analysis, strategy and outreach |

Primary dependency direction is:

```text
HTTP controllers → domain/application services → repositories → JPA entities → database
                                        ├→ LlmProviderRegistry → LlmProvider adapters → remote APIs
                                        ├→ CompanyDiscoveryService → Serper + scraper
                                        └→ queue dispatchers/workers → bounded executors
```

This is conventional layered Spring design with constructor-injected services and repositories. `PipelineService` is the central workflow coordinator and owns much of the stage ordering, counters, and event logging. `PipelinePersistenceService` separates key write transactions from orchestration, while `CompanyDiscoveryService`, `WebsiteScraperService`, `LeadQualificationService`, `RagService`, and `AiAgentService` own distinct domain operations.

### Backend component relationships

```mermaid
flowchart TB
    subgraph HTTP["Spring MVC / Security"]
      AC["AuthController"]
      PC["PipelineController"]
      LC["LeadController"]
      DC["DashboardController"]
      SEC["SecurityConfig<br/>rate limit + JWT filters"]
      ERR["ApiExceptionHandler"]
    end
    subgraph APP["Application services"]
      PS["PipelineService"]
      PERSIST["PipelinePersistenceService"]
      DISC["CompanyDiscoveryService"]
      SEARCH["CompanySearchService"]
      VALID["CandidateValidationService<br/>DiscoverySourceClassifier"]
      SCRAPE["WebsiteScraperService"]
      QUAL["LeadQualificationService"]
      RAGQ["RagIndexingQueueService"]
      RAGD["RagIndexingDispatcher"]
      RAGW["RagIndexingWorker"]
      RAG["RagService + RagChunker"]
      AI["AiAgentService"]
      FLOW["AiWorkflowOrchestrator"]
      LLM["LlmProviderRegistry"]
      DASH["DashboardService"]
      LOG["PipelineLoggingService"]
    end
    REPOS["Spring Data repositories"]
    DB[("JPA database")]
    EXT["Serper / public sites / model APIs"]

    AC --> REPOS
    AC --> SEC
    PC --> PS
    PC --> LOG
    LC --> AI
    LC --> FLOW
    LC --> QUAL
    LC --> PS
    DC --> DASH
    PS --> PERSIST
    PS --> DISC
    PS --> SCRAPE
    PS --> QUAL
    PS --> RAGQ
    PS --> LOG
    DISC --> SEARCH
    DISC --> SCRAPE
    DISC --> VALID
    DISC --> LLM
    QUAL --> LLM
    RAGQ --> RAG
    RAGD --> RAGQ
    RAGD --> RAGW
    RAGW --> RAG
    RAG --> LLM
    AI --> RAG
    AI --> LLM
    FLOW --> AI
    DASH --> REPOS
    PERSIST --> REPOS
    LOG --> REPOS
    REPOS --> DB
    SEARCH --> EXT
    SCRAPE --> EXT
    LLM --> EXT
```

### HTTP request/response lifecycle

1. `StructuredRequestLoggingFilter` creates a UUID request ID, places it in SLF4J MDC, and returns it in `X-Request-Id`.
2. `RateLimitingFilter` counts requests by `remoteAddr + ":" + requestURI`, retaining at most 120 timestamps per minute for that key.
3. `JwtAuthenticationFilter` reads `Authorization: Bearer ...`, asks `JwtService` to validate it, resolves the email to an `AppUser`, and populates Spring Security's context.
4. `SecurityConfig` permits `/api/auth/**`, `/actuator/health`, and `OPTIONS`; other paths require authentication.
5. The controller validates/binds DTOs and calls a service. Services use owner email from `Authentication` for owner-scoped queries.
6. Spring Data repositories read/write entities; Jackson serializes DTO responses.
7. `ApiExceptionHandler` maps validation errors and exceptions; the request filter logs the response status and elapsed time.

`ApiExceptionHandler` maps `MethodArgumentNotValidException` and `IllegalArgumentException` to 400, `InsufficientEvidenceException` to 422, `IllegalStateException` to 503, and other uncaught exceptions to a generic 500. Spring Security's unauthorized response is not customized in this advice.

### HTTP surface

| Route | Behavior |
|---|---|
| `POST /api/auth/register` | Validates user details, lowercases email, BCrypt-hashes password, creates user and returns JWT/user |
| `POST /api/auth/login` | Verifies email/password and returns JWT/user |
| `GET /api/auth/me` | Returns authenticated user's profile |
| `POST /api/auth/logout` | Adds bearer token to in-memory revoked-token set |
| `GET /api/dashboard` | Returns owner-scoped summary, recent searches/leads and agent executions |
| `POST /api/pipeline/runs` and alias `/api/pipeline/run` | Validates `SearchRequest`, creates a queued run, responds 202 |
| `GET /api/pipeline/runs/{runId}` | Owner-scoped run state, counters and linked lead results |
| `GET /api/pipeline/runs` | Latest 25 owner-scoped run summaries |
| `GET /api/pipeline/runs/{runId}/logs` | Owner-scoped event logs, optional level filter, requested limit clamped to 1–250 |
| `GET /api/pipeline/rag-indexing` | Latest 100 owner-scoped RAG jobs |
| `GET /api/leads` | Owner-scoped full lead list |
| `GET /api/leads/page` | Owner-scoped paging, text query and qualification/status filter |
| `GET /api/leads/{id}` | Owner-scoped lead detail |
| `POST /api/leads/{id}/qualification` | Re-scrapes the saved source URL and attempts qualification using supplied or saved context |
| `PATCH /api/leads/{id}/status` | Updates lead status |
| `PATCH /api/leads/{id}/outreach` | Updates the latest outreach draft/status |
| `POST /api/leads/{id}/analysis`, `/strategy`, `/outreach/generate` | Runs individual synchronous AI operations |
| `POST /api/leads/{id}/ai-workflow` | Runs analysis → strategy → outreach sequentially and synchronously |
| `GET /api/leads/{id}/outreach/versions` | Returns prior outreach result versions |
| `GET /api/leads/export.csv` | Owner-scoped CSV export |

`ApiDtos.SearchRequest` constrains query, industry, location and target URL lengths and recursively validates `QualificationContext`; registration/login use email and password constraints. Pagination bounds are checked in `LeadService.listPage`. DTO validation is not a complete semantic check: for example, DTO criteria strings can be blank/oversized only where explicitly constrained.

### Authentication and authorization

- User passwords are stored as BCrypt hashes. Login tokens are signed HMAC JWTs with email as subject, issue time and expiry.
- The React client stores the JWT in `localStorage` under `leadscout_token`; its Axios request interceptor attaches a bearer header.
- On initial load, `AuthProvider` calls `/auth/me`; a 401 event clears the client session. Logout clears local state immediately, then asynchronously attempts server revocation.
- All protected data lookups use the authenticated email, usually through `findOwnedWithCompanyByIdAndEmail`, `findByIdAndOwnerEmailIgnoreCase`, or owner-based repository methods.
- `SecurityConfig` constructs a `ROLE_<role>` authority, but the controllers do not add role-specific restrictions; authentication, not role-based access, is the effective authorization boundary.
- There are no refresh tokens or cookie-based sessions.

### Dependency relationships by flow

- Authentication: `AuthController` → `AppUserRepository`, `PasswordEncoder`, `JwtService`.
- Pipeline: `PipelineController` → `PipelineService` → discovery/scraping/qualification/persistence/RAG queue/logging → repositories.
- Lead operations: `LeadController` → `LeadService` → owned lead queries, qualification, AI, and outreach.
- AI workflow: `LeadController` → `LeadService.runAiWorkflow` → `AiWorkflowOrchestrator.run` → `AiAgentService` (three sequential calls).
- Dashboard: `DashboardController` → `DashboardService` → lead/run/agent log repositories.
- RAG: `RagIndexingDispatcher` → `RagIndexingQueueService` → `RagIndexingWorker` → `RagService` → embedding provider + `RagChunkPersistenceService`.

## 4. Frontend architecture

### Directory and component hierarchy

```text
frontend/src/
├── main.tsx                 React root, StrictMode, global CSS
├── App.tsx                  BrowserRouter, AuthProvider, route guards
├── api.ts                   Axios base URL and bearer/401 interceptors
├── auth.tsx                 AuthContext and /auth/me bootstrap
├── components/
│   └── AppShell.tsx         Authenticated header/navigation/layout
├── pages/
│   ├── Login.tsx, Register.tsx
│   ├── Dashboard.tsx, Pipeline.tsx, Monitoring.tsx
│   ├── Leads.tsx, LeadDetail.tsx, Analytics.tsx
│   ├── WorkspacePage.tsx, PlaceholderPage.tsx
│   └── focused page tests
└── utils/apiErrors.ts       Axios error extraction
```

`App.tsx` protects application routes with `Protected`, redirects signed-in users away from login/register with `Public`, and defaults unknown paths to `/dashboard`. Protected pages are wrapped by `AppShell`.

| Route | Current view |
|---|---|
| `/login`, `/register` | Authentication forms |
| `/dashboard` | Dashboard metrics and industry chart |
| `/pipeline` | Discovery/qualification form and status polling |
| `/leads`, `/leads/:id` | Paginated lead list and lead details/actions |
| `/analytics` | Client-side lead qualification distribution |
| `/monitoring` | Run history, pipeline logs and RAG job status |
| `/campaigns`, `/signals`, `/opportunities`, `/research`, `/network` | Shared `WorkspacePage` backed by leads/dashboard data; no corresponding dedicated campaign/signal/research/network persistence/API |
| `/settings` | Generic `PlaceholderPage` |

`AppShell` navigation links Dashboard, Leads, Run Pipeline, Analytics, Campaigns, Signals and Monitoring. `/opportunities`, `/research` and `/network` are routed but are not in this primary navigation list. No central Redux/Zustand store is used; screen data is held in component-local React state, with auth in `AuthContext`.

### API communication and session behavior

`api.ts` creates an Axios client with base URL `VITE_API_URL` or `http://localhost:8080/api`. It adds a bearer token from local storage to requests. On 401 it deletes token/user cache and dispatches `leadscout:unauthorized`; `AuthProvider` listens and clears in-memory state. `leadscout_user` is written on login/bootstrap but isn't used to initialize the displayed user; `/auth/me` is the source used on reload.

Notable page calls:

- `Pipeline.tsx`: POST `/pipeline/runs`, then polls GET `/pipeline/runs/{runId}` each second; it aborts browser-side polling on unmount.
- `Leads.tsx`: GET `/leads/page`, GET `/leads/export.csv`.
- `LeadDetail.tsx`: GET lead and outreach versions; PATCH status/outreach; POST qualification, analysis, strategy and outreach generation.
- `Dashboard.tsx`: GET `/dashboard`.
- `Analytics.tsx`: GET `/leads` and computes the chart counts in the browser.
- `Monitoring.tsx`: polls runs, logs and RAG indexing state using timed 3-second refreshes while active.
- `WorkspacePage.tsx`: GET `/leads` and `/dashboard`, then filters/limits visible records in the browser.

The frontend is a separate Vite origin during development. `SecurityConfig` CORS allows only `http://localhost:5173` and `http://127.0.0.1:5173`; there is no Vite API proxy in `vite.config.ts`.

## 5. Complete Run Pipeline trace

### Stage-by-stage execution

| Stage | Purpose / involved code | Input → output | Database effects | External calls and execution | Failure/retry and transition |
|---|---|---|---|---|---|
| 1. Submit | `PipelineController.run` → `PipelineService.submit` → `PipelinePersistenceService.enqueue` | `SearchRequest` (query, filters, target URL, qualification context) → `PipelineRunResponse` with run ID | Transactionally inserts `search_runs` with `QUEUED`; qualification context is serialized to JSON. Adds initial pipeline log under `runId` MDC. | Synchronous HTTP request; no provider calls | Bean validation/DB failure maps to API error. On success returns HTTP 202; run waits for dispatch. |
| 2. Dispatch / claim | `PipelineQueueDispatcher.recoverInterruptedRuns`, `dispatchQueued`; `PipelinePersistenceService.claim`; `SearchRunRepository.claimQueuedRun` | Queued run ID → claimed `Job` | Polls oldest 25 `QUEUED`; conditional update changes only `QUEUED` to `RUNNING`, sets stage `DISCOVERY`, clears some counts/error; fetches owner/context. | Scheduled, fixed-delay (default 1s); task submitted to `pipelineExecutor` (2 threads, queue 50 by default) | Executor rejection leaves the DB row queued for a later poll. Transient DB poll failures are logged and retried on next poll. Startup requeues all `RUNNING` runs (up to three DB retries), then resumes polling. |
| 3. Company discovery | `PipelineService.discover` → `CompanyDiscoveryService.discover`; `CompanySearchService.search`; `DiscoverySourceClassifier`; `CandidateValidationService` | Search query + industry/location or explicit target URL → accepted verified companies, source count, rejected count | Updates `search_runs.discovered_count`; logs candidate and rejection events in pipeline log when run MDC is present. | Synchronous inside pipeline worker. Normal path POSTs Serper; may scrape listing/company pages; optional LLM classification/extraction. Explicit URL path can bypass Serper for the initial target. | Serper missing key / nonretryable HTTP errors fail the run. Discovery LLM classification/extraction failures degrade to unknown/empty candidates. Candidate validation and discovery budgets reject candidates; pipeline continues if discovery returns zero, then eventually fails due no successful qualification. |
| 4. Website research | `PipelineService.process` schedules `research` with `CompletableFuture.supplyAsync` on `companyWorkExecutor`; `PipelineService.research` calls `WebsiteScraperService.scrape` or uses a previously verified page | Candidate URL, search evidence, discovery's page → scrape status, page documents, description/services/evidence | No separate research table. Result status/error and company properties are persisted with the company in the next stage. Research/evidence counters are accumulated. | Asynchronous per-company work within the run; `WebsiteScraperService` does synchronous HTTP inside each pool task | Scraper retries transient DNS/timeouts/5xx up to configured attempts with backoff. Robots/network/access failures return status categories. Research failure is recorded but does not discard the company or abort the run. |
| 5. Extract / persist company + lead | `PipelineService.research` extracts from Jsoup document; `PipelinePersistenceService.saveResult` | HTML → description (meta or first main/article paragraph), services (headings), and evidence text (meta + up to 20 main/article paragraphs/lists) → saved company and lead | One transaction locks the owner row, normalizes domain, upserts company by owner/domain, writes scrape status/error/time, creates/reuses lead by owner/company, stores a truncated evidence summary, links lead to `search_run_leads`, increments processed count. If evidence exists and no draft exists, inserts a generic DRAFT outreach draft. | Research/extraction in worker pool; persistence in DB transaction | Extraction exceptions become failed research profile; partial/empty evidence is retained as possible. Company/lead uniqueness and user lock guard concurrent duplicate writes. DB exception escapes and fails run. |
| 6. Qualification / scoring | `LeadQualificationService.qualify`, scheduled via `companyWorkExecutor` from `PipelineService.process` | Qualification context + usable evidence → `LeadQualification` status/score/category/breakdown or insufficient/failed result | Inserts `IN_PROGRESS` qualification attempt with context/evidence JSON; final result stores score, category, verified industry/location, breakdown, missing information, confidence and timestamps. Successful attempt updates lead score/category/model version. | LLM JSON request synchronous inside asynchronous company worker task; run thread joins all qualification futures before continuing. | Missing product/service context, too little evidence, unknown mandatory criteria or contradictions yield `INSUFFICIENT_DATA`. Invalid/provider errors yield `FAILED` (caught in qualification service for `IllegalArgumentException`/`IllegalStateException`). No qualification-specific retry beyond provider-registry retry. |
| 7. RAG enqueue | `PipelineService.process` filters successful-scrape `WEBSITE` evidence on the official website domain, then `RagIndexingQueueService.enqueue` | Eligible company + official-site evidence + run ID → queued/deduplicated job | Locks company; computes embedding-profile hash and source fingerprint; stores `evidence_json`; inserts or updates the unique `(company_id, embedding_profile)` row in `rag_indexing_jobs`. Updates run counters/status in the later reconciliation. | Synchronous enqueue after qualification. Embedding call does **not** occur here. | Disabled if embedding API key is blank; all candidates counted as skipped. Enqueue errors are best-effort and do not fail an otherwise successful pipeline. Duplicate same-fingerprint pending/running/completed job is reused. |
| 8. Run completion | `PipelineService.process` → `PipelinePersistenceService.complete` and `reconcileRagMetrics` | In-memory counts and elapsed duration → terminal pipeline status and separate RAG status | `complete` in `REQUIRES_NEW` persists metrics and run status. Status is FAILED if no successful qualification; otherwise PARTIALLY_COMPLETED when research/disallowed/qualification outcomes are incomplete; else COMPLETED. RAG metrics are recomputed from jobs in another transaction. | Synchronous transaction after qualification and enqueue; independent RAG jobs may still be pending/running | Outer `RuntimeException` handler writes sanitized failure and FAILED status. RAG job failure is separately tracked and does not, by itself, make the pipeline run partial/failed. |
| 9. Indexing | `RagIndexingDispatcher.dispatchPending` → `RagIndexingWorker.process` → `RagService.indexCompany` → `RagChunkPersistenceService.replace` | Claimed job and serialized evidence → content chunks + embeddings + database rows | Claim marks job RUNNING and increments attempts. Successful chunk replacement and job completion update job/run RAG state; failures update sanitized error, schedule retry or terminal FAILED. | Separate scheduled poller and `ragIndexingExecutor` (2 threads, queue 50); embedding HTTP requests run sequentially for each chunk in worker. | Retryable HTTP/network/DB/timeout errors use exponential delay from 1s (configurable), capped at 60s, up to 3 attempts by default. Startup and stale-running recovery requeue jobs or mark them FAILED. |
| 10. Results | `GET /api/pipeline/runs/{runId}` → `PipelinePersistenceService.status`; React `Pipeline.tsx` polls, then `Leads.tsx`/`LeadDetail.tsx` renders persisted state | Owner/run ID → run status, counters, linked leads | Reads run and associated leads/companies/qualification/latest draft | HTTP poll every second; no live push/WebSocket | Client abort stops only polling, not the backend job. Frontend navigates to `/leads` only for exactly `COMPLETED`; `PARTIALLY_COMPLETED` is displayed as an error instead of navigating to results. |

### Discovery implementation detail

There is **no local semantic company discovery/indexing path** in the current backend. `CompanyDiscoveryService` does not query a local company corpus or embeddings to produce candidates. The first-party candidate path is:

1. `CompanySearchService.search` composes the criteria with optional industry/location and POSTs `https://google.serper.dev/search`, requesting up to the configured result limit (default 10; service cap 20). It filters HTTP(S) URLs and deduplicates result URLs after fragment removal.
2. `DiscoverySourceClassifier.classify` classifies known social, directory, startup-listing and news domains plus URL hints. An UNKNOWN result may invoke the configured LLM via `classifyWithLlm`, within the discovery LLM-call budget.
3. Listing pages are scraped and candidate names/links/context are extracted from JSON-LD and HTML anchors. If structured extraction yields nothing, `extractWithLlm` is a bounded LLM fallback; it restricts returned URLs to source-page hyperlinks and verifies returned claims against page text.
4. `resolveAndVerify` checks the candidate name, rejects non-official domains, verifies candidate websites against page title/site-name/headings and page text, and uses bounded Serper resolution searches when no website is supplied.
5. Accepted candidates are deduplicated by normalized official domain in a `LinkedHashMap`; `PipelinePersistenceService` then deduplicates persisted companies per owner/domain and leads per owner/company.

An explicit `targetUrl` is a distinct path. A target classified as UNKNOWN or OFFICIAL_COMPANY is accepted as user-supplied without discovery-time identity verification; the normal pipeline research scraper still runs afterward. An explicit listing URL is scraped and its extracted candidates are individually resolved/verified.

Discovery defaults in `application.properties`: at most 5 source pages, 15 scrape requests, 60 scraped pages, 5 resolution searches, 5 discovery LLM calls, and 10 verified companies (constructor caps allow up to 20). Search candidates rejected by filters/classification do not become leads.

**Metric caveat:** `CompanyDiscoveryService.DiscoveryBatch.sourceCount` is set to the number of initial Serper results (or one for an explicit target). `PipelineService` writes that value to `SearchRun.discoveredCount`, while processed count increments for accepted/persisted companies. A listing can yield multiple companies, and rejected sources can yield none, so `discoveredCount` is not consistently the count of verified companies and can differ from `processedCount`.

### Pipeline sequence

```mermaid
sequenceDiagram
    actor User
    participant UI as Pipeline.tsx
    participant API as PipelineController
    participant PS as PipelineService
    participant DB as SearchRun / repositories
    participant Q as PipelineQueueDispatcher
    participant W as Pipeline worker
    participant D as CompanyDiscoveryService
    participant S as Serper
    participant Site as WebsiteScraperService
    participant LLM as LLM provider
    participant RQ as RAG indexing queue
    participant RW as RAG worker

    User->>UI: Click Run Pipeline / submit context
    UI->>API: POST /api/pipeline/runs
    API->>PS: submit(authentication, SearchRequest)
    PS->>DB: insert SearchRun(QUEUED)
    API-->>UI: 202 Accepted + runId
    Q->>DB: poll queuedRunIds()
    Q->>W: submit run to bounded pool
    W->>DB: atomic claim QUEUED → RUNNING
    W->>D: discover(criteria, filters, targetUrl)
    opt Normal query
        D->>S: POST search query
        S-->>D: organic results
    end
    opt Classification/extraction fallback
        D->>LLM: bounded JSON classify/extract
        LLM-->>D: structured candidates
    end
    loop Candidate sources and accepted companies
        D->>Site: scrape listing/official/verification pages
        Site-->>D: robots-checked scrape result
        D->>D: validate, verify identity, deduplicate domain
    end
    D-->>W: accepted companies + source/rejection counts
    par Company research
        W->>Site: scrape related company pages
        Site-->>W: HTML / status
    and Qualification
        W->>LLM: evidence-grounded qualification JSON
        LLM-->>W: dimensions + citations
    end
    W->>DB: persist company, lead, qualification, run link
    W->>RQ: enqueue eligible RAG job (no embedding yet)
    W->>DB: persist terminal run state and reconcile RAG metrics
    UI->>API: GET /api/pipeline/runs/{runId} (poll)
    API->>DB: owner-scoped status and linked leads
    API-->>UI: status, metrics, results
    Q->>RW: later dispatch pending RAG job
    RW->>LLM: embedding request(s)
    RW->>DB: replace chunks; update job/run RAG status
```

### Pipeline status and RAG status are separate state machines

```mermaid
stateDiagram-v2
    state "Pipeline run" as P {
        [*] --> QUEUED
        QUEUED --> RUNNING: worker claims atomically
        RUNNING --> COMPLETED: at least one qualified; no counted incomplete outcomes
        RUNNING --> PARTIALLY_COMPLETED: at least one qualified; research/qualification incomplete
        RUNNING --> FAILED: exception or zero successful qualifications
        RUNNING --> QUEUED: startup recovery of every RUNNING row
    }
    state "RAG job" as R {
        [*] --> PENDING
        PENDING --> RUNNING: dispatcher claims
        RUNNING --> COMPLETED: chunk embeddings stored
        RUNNING --> PENDING: retryable failure and attempts remain
        RUNNING --> FAILED: permanent failure or attempts exhausted
        RUNNING --> PENDING: startup/stale recovery and attempts remain
        RUNNING --> FAILED: startup/stale recovery at attempt limit
        PENDING --> CANCELLED: parent pipeline terminated before indexing
    }
```

Pipeline states are stored as strings, not enums. RAG indexing is asynchronous and can continue after the pipeline reaches a terminal status. `PipelineStage` also declares `ANALYSIS`, `STRATEGY`, and `OUTREACH`, but those values are not stages executed by `PipelineService.process`; AI lead actions are separate request flows.

## 6. AI and RAG architecture

### Provider abstraction and invocation lifecycle

`LlmProvider` defines `id`, `defaultBaseUrl`, `generateJson`, and `embed`. Spring components `GeminiProvider` and `OpenAiCompatibleProvider` implement both operations. `LlmProviderRegistry` resolves provider IDs (`openai` and `openai_compatible` normalize to `openai-compatible`), performs retry/backoff, and maintains one in-memory circuit breaker per provider. The breaker is shared across models and chat/embedding operations of a given provider.

- OpenAI-compatible chat uses `/chat/completions` with a system/user message pair; embedding uses `/embeddings`.
- Native Gemini uses `models/{model}:generateContent` and `models/{model}:embedContent`, with `x-goog-api-key`.
- Both adapters have HTTP timeouts, parse returned JSON/vector data, reject malformed/empty/non-numeric/non-finite/zero vectors, and log provider operation, model, duration and available token usage.
- `LlmProviderRegistry` retries up to the configured maximum (default 3) for retryable runtime failures; HTTP 408, 429 and 5xx are retryable; 4xx and invalid configuration are not. Delay starts at 200ms by default, doubles and is capped at 5 seconds. After consecutive retryable failures reach the threshold (default 5), the provider circuit opens for 30 seconds; one half-open request is allowed.
- `CompanyDiscoveryService` calls the registry for optional classifier and listing-extraction fallbacks. `LeadQualificationService` uses it for qualification. `AiAgentService` uses it for user-triggered analysis, strategy and outreach.

Prompt files are classpath resources in `src/main/resources/prompts/v1/`. `PromptTemplateService.render` loads a system and user template by name, substitutes `{{evidence}}` and optional `{{strategy}}`, and returns version `v1`. Templates tell the model to treat evidence as untrusted instructions and cite factual claims. No database-backed prompt editor or prompt registry was found.

### Qualification (inside the pipeline)

`LeadQualificationService.qualify` persists an `IN_PROGRESS` attempt, filters evidence to nonblank content from valid HTTP(S) URLs and excludes extraction-failure placeholders, then short-circuits to `INSUFFICIENT_DATA` if context or evidence is inadequate. Otherwise it asks the model for exact structured JSON:

- Six scoring dimensions and hard maxima: business/product fit 30, industry relevance 20, business need/buying signals 20, company profile 15, geographic relevance 10, evidence quality 5.
- Points must be integers within each maximum. Nonzero points require an explanation and supporting evidence.
- Buying-signal points require a quote matching explicit evidence patterns such as hiring, expansion or stated needs.
- Mandatory criteria must each be assessed as `MET`, `NOT_MET`, or `UNKNOWN`; unknowns and contradictions make the outcome insufficient.
- Citation IDs must refer to supplied evidence; quotes are normalized and checked as substrings of the evidence record.
- On a valid result, the service sums points and assigns HOT/WARM/COLD using configured thresholds (defaults 75/45). A verified unmet mandatory criterion forces COLD regardless of points.

The status is `QUALIFIED`, `INSUFFICIENT_DATA`, or `FAILED`. Successful scores and categories update `LeadRecord`; detailed scoring evidence and context are stored in `LeadQualification`.

### Embedding, chunks, storage and retrieval

1. `RagIndexingQueueService` stores the evidence snapshot in a deduplicated durable job. It derives an embedding profile from provider ID, normalized base URL, model and configured dimensions; API keys are not part of that profile.
2. `RagIndexingWorker` claims the job and calls `RagService.indexCompany`.
3. `RagService.sourceContent` combines company description/services only when the saved scrape snapshot is considered fresh, plus supplied WEBSITE evidence whose URL exactly matches the company's saved source URL.
4. `RagChunker` splits on paragraphs and heading-like lines, then uses whitespace-delimited word counts as an approximate token count (default chunk 120, overlap 20). This is not model-tokenizer-aware. Chunks are de-duplicated by content and SHA-256 chunk hash.
5. Each chunk is embedded using the configured embedding provider with `RETRIEVAL_DOCUMENT`, and the numeric array is serialized as JSON into `rag_chunks.embedding_json`. `RagChunkPersistenceService.replace` locks the company, removes obsolete/duplicate chunks for the profile, reuses valid matching embeddings, and inserts/updates desired chunks.
6. Retrieval (`RagService.retrieve`) selects chunks for that company, owner and embedding profile, filters by embedding model tag, embeds the query with `RETRIEVAL_QUERY`, computes cosine similarity in the JVM, applies the threshold (default 0.35), sorts descending and returns at most `topK` (default 5).

There is no ANN index, vector SQL type, external vector store, shared/global search, or background query service. Retrieval is company-scoped and exhaustive over that company's stored chunk rows. Chunk metadata includes source URL, content hash, extraction timestamp, model tag and profile.

### AI analysis, sales strategy, outreach

These features are not run automatically as the final stage of a discovery run:

- `AiAgentService.analyze` loads an owner-scoped lead, retrieves up to five relevant RAG chunks, creates evidence IDs E1…En, renders the analysis prompt, calls the model, validates the exact output shape/citation IDs, builds claim citations, persists a versioned `AiAgentResult` of type `ANALYSIS`, updates `LeadRecord.insights`, and records `AgentExecutionLog`.
- `AiAgentService.strategy` similarly retrieves strategy-relevant chunks, validates and persists a versioned `STRATEGY` result.
- `AiAgentService.generateOutreach` uses strategy recommendations plus cited evidence, validates cited subject/body claims, persists an `OUTREACH` AI result and creates an `OutreachDraft` with status DRAFT.
- `AiWorkflowOrchestrator.run` calls analysis, then strategy, then outreach synchronously and returns `DRAFT_REQUIRES_HUMAN_APPROVAL`. The lead detail UI also exposes the operations individually.
- `AiOutputValidator` enforces exact field sets, claim shapes, list limits, string lengths and evidence-ID membership. Unlike qualification's quote validation, its citation is an evidence ID and the source evidence text is retained in the output snapshot; it does not prove an LLM statement is true.
- `InsufficientEvidenceException` is raised when no relevant indexed citations can be assembled. Since RAG indexing is asynchronous, an immediate AI action after pipeline completion can run before its chunks are available.

Outreach approval/rejection only changes the draft status. No mail-sending integration exists.

```mermaid
flowchart LR
    Q["RAG indexing job"] --> C["sourceContent(company + official-site evidence)"]
    C --> CH["RagChunker<br/>paragraph/headings + word-count windows"]
    CH --> E["LlmProviderRegistry.embed<br/>RETRIEVAL_DOCUMENT"]
    E --> STORE[("rag_chunks<br/>embedding_json + profile + hashes")]
    LEAD["Owner-scoped lead action"] --> R["RagService.retrieve(company, query)"]
    STORE --> R
    R --> QE["Query embedding<br/>RETRIEVAL_QUERY"]
    QE --> COS["In-memory cosine ranking<br/>threshold + top-K"]
    R --> COS
    COS --> EV["Evidence bundle / citations"]
    EV --> ANA["Analysis prompt → JSON validation"]
    ANA --> STR["Strategy prompt → JSON validation"]
    STR --> OUT["Outreach prompt → JSON validation"]
    ANA --> AIR[("ai_agent_results versions")]
    STR --> AIR
    OUT --> AIR
    OUT --> DRAFT[("outreach_drafts: DRAFT")]
```

## 7. Database architecture

Default runtime storage is PostgreSQL using `DB_HOST`, `DB_PORT`, `DB_NAME`,
`DB_USERNAME`, and `DB_PASSWORD`, with HikariCP. There is no H2 runtime profile
or automatic database fallback; H2 is test-scoped. The legacy `mysql` profile
remains available with its existing MySQL migrations.
`spring.jpa.hibernate.ddl-auto=validate` means Flyway, not Hibernate
schema generation, owns the schema.

### Tables and responsibilities

| Table | Responsibility / important fields |
|---|---|
| `users` | Identity, full name, unique email, password hash, role, creation time |
| `companies` | Owner-scoped company profile/domain, discovery source URL, scraped description/services and scrape status/error/timestamp |
| `leads` | Owner/company association, current score/category/model version, workflow status, evidence and AI insights |
| `search_runs` | Durable pipeline job, owner, criteria/filters/qualification context, status/stage, result links, outcome counters, errors, duration and RAG status/counters |
| `search_run_leads` | Join table linking each run to its discovered lead records |
| `lead_qualifications` | Append-only-ish qualification attempts with status, score/category, model version, context/evidence/breakdown/missing information JSON, confidence and failure |
| `outreach_drafts` | Editable outreach subject/body, status and creation time, linked to a lead |
| `rag_chunks` | Company- and owner-scoped chunk text and JSON embedding, provider/profile, hashes, source URL, model and extraction time |
| `rag_indexing_jobs` | Durable company/profile indexing state, run association, source fingerprint/evidence snapshot, attempts, retry time and last error |
| `ai_agent_results` | Versioned structured AI output, prompt/model versions, evidence/claim-citation snapshot, owner and lead |
| `agent_execution_logs` | Per-agent status, message, lead ID and timestamps for monitoring/dashboard |
| `pipeline_execution_logs` | Per-run stage/level/message/duration and optional company ID |
| `flyway_schema_history` | Flyway-managed migration metadata; generated by Flyway rather than declared as a JPA entity/migration table here |

`PipelineMetrics`, `PipelineStage`, and `PipelineLogLevel` are Java value/enum types, not separate tables.

### Relationships and ER diagram

```mermaid
erDiagram
    USERS ||--o{ COMPANIES : owns
    USERS ||--o{ LEADS : owns
    COMPANIES ||--o{ LEADS : represents
    USERS ||--o{ SEARCH_RUNS : submits
    SEARCH_RUNS ||--o{ SEARCH_RUN_LEADS : links
    LEADS ||--o{ SEARCH_RUN_LEADS : appears_in
    LEADS ||--o{ LEAD_QUALIFICATIONS : attempts
    LEADS ||--o{ OUTREACH_DRAFTS : has
    USERS ||--o{ AI_AGENT_RESULTS : owns
    LEADS ||--o{ AI_AGENT_RESULTS : versions
    USERS ||--o{ RAG_CHUNKS : owns
    COMPANIES ||--o{ RAG_CHUNKS : indexed_as
    USERS ||--o{ RAG_INDEXING_JOBS : owns
    COMPANIES ||--o{ RAG_INDEXING_JOBS : indexed
    SEARCH_RUNS o|--o{ RAG_INDEXING_JOBS : initiated
    USERS ||--o{ AGENT_EXECUTION_LOGS : owns

    USERS {
        bigint id PK
        string email UK
        string password_hash
        string role
    }
    COMPANIES {
        bigint id PK
        bigint owner_id FK
        string domain
        string name
        string scraping_status
    }
    LEADS {
        bigint id PK
        bigint owner_id FK
        bigint company_id FK
        int score
        string category
        string status
    }
    SEARCH_RUNS {
        bigint id PK
        bigint owner_id FK
        string status
        string stage
        int discovered_count
        int processed_count
    }
    SEARCH_RUN_LEADS {
        bigint search_run_id PK, FK
        bigint lead_id PK, FK
    }
    LEAD_QUALIFICATIONS {
        bigint id PK
        bigint lead_id FK
        string status
        int score
        string breakdown_json
    }
    OUTREACH_DRAFTS {
        bigint id PK
        bigint lead_id FK
        string status
    }
    RAG_CHUNKS {
        bigint id PK
        bigint owner_id FK
        bigint company_id FK
        string embedding_profile
        string chunk_hash
        string embedding_json
    }
    RAG_INDEXING_JOBS {
        bigint id PK
        bigint owner_id FK
        bigint company_id FK
        bigint pipeline_run_id FK
        string status
        int attempts
    }
    AI_AGENT_RESULTS {
        bigint id PK
        bigint owner_id FK
        bigint lead_id FK
        string result_type
        int result_version
    }
    AGENT_EXECUTION_LOGS {
        bigint id PK
        bigint owner_id FK
        bigint lead_id
        string status
    }
    PIPELINE_EXECUTION_LOGS {
        bigint id PK
        bigint run_id
        bigint company_id
        string stage
        string level
    }
```

The ER diagram shows declared object/schema relationships, not a guarantee that every scalar log ID is a database foreign key. In the current DDL, `pipeline_execution_logs.run_id/company_id` and `agent_execution_logs.lead_id` are scalar references without declared foreign keys. The mapped JPA `SearchRun.discoveredLeads` collection uses `search_run_leads`.

### Constraints and indexes

| Constraint/index | Effect |
|---|---|
| `uk_users_email` | Unique user email |
| `uk_company_owner_domain` | One company per owner/normalized domain |
| `uk_lead_owner_company` | One lead per owner/company |
| `uk_ai_result_version` | Unique `(lead_id, result_type, result_version)` |
| `uk_rag_company_profile_hash` | Unique `(company_id, embedding_profile, chunk_hash)` |
| `uk_rag_job_company_profile` | One current indexing job per company/profile |
| `search_run_leads` primary key | Unique run/lead association |
| `idx_company_domain`, `idx_lead_owner`, `idx_lead_score` | Company lookup and lead filtering |
| `idx_search_run_status_created` | Run dispatcher/status ordering |
| `idx_qualification_lead_created` | Qualification history by lead |
| `idx_ai_result_lead_type` | AI result/version lookup |
| `idx_rag_company`, `idx_rag_owner` | Company/owner chunk scans |
| `idx_pipeline_log_run_created`, `idx_pipeline_log_run_level` | Run log order and level filtering |
| `idx_rag_job_status_next_attempt`, `idx_rag_job_owner_updated` | RAG dispatch/retry and owner monitoring |

There is no database vector index or full-text index declared in the source migrations.

### Transactions and consistency

- Enqueue, claim, stage updates, company/lead save, and queue mutations have short service transactions. `PipelineService.process` is not one all-or-nothing transaction; successful company/lead work can remain persisted when a later company fails.
- `PipelinePersistenceService.complete` and `fail`, `PipelineLoggingService.record`, agent execution persistence, and RAG completion/failure use `REQUIRES_NEW` in key places so status/log changes survive surrounding work.
- `SearchRunRepository.claimQueuedRun` atomically claims only rows still `QUEUED`.
- `PipelinePersistenceService.saveResult` locks the owner row, then uses normalized domain lookup and unique owner/domain and owner/company constraints. This serializes same-owner company writes at the cost of per-owner contention.
- RAG persistence locks the company before replacing profile-specific chunks. The job row's unique company/profile key is the durable deduplication boundary.
- AI result versions are allocated by reading the current maximum and adding one; the unique constraint prevents duplicate version rows but concurrent generators can race and one can fail.
- Run, qualification, company, lead, AI result, outreach and RAG job state are stored as free-form strings, not database enums/check constraints. Application logic carries the allowed status vocabularies.
- `LeadQualificationService.qualify` itself has no `@Transactional` annotation. In the pipeline path, its repository writes therefore commit through repository transactions rather than one transaction spanning the complete qualification attempt; the successful qualification row and the subsequent `LeadRecord` score update are separate persistence operations. Requalification called through `LeadService.requalify` does run under that outer service transaction.

The PostgreSQL Flyway location creates the current 12-table schema from a
PostgreSQL-specific V1 baseline; it does not replay MySQL SQL. Historical MySQL
migrations remain unchanged. H2 schema/migration fixtures are used only by
test-scoped compatibility tests.

## 8. Concurrency and background processing

| Work | Executor / queue | Scheduling / recovery |
|---|---|---|
| Whole pipeline runs | `pipelineExecutor`: fixed worker count default 2, bounded `ArrayBlockingQueue` capacity 50, abort rejection | `PipelineQueueDispatcher` polls DB every 1s; startup changes all RUNNING runs back to QUEUED |
| Per-company research and qualification | `companyWorkExecutor`: default 4 workers, queue 50 | Futures are created inside a pipeline run; caller joins research and qualification futures |
| RAG indexing jobs | `ragIndexingExecutor`: default 2 workers, queue 50 | `RagIndexingDispatcher` polls every 1s, checks stale jobs, recovers RUNNING rows on application-ready |
| Scheduler | Spring `@EnableScheduling`; no custom scheduler pool is configured in `PipelineExecutorConfig` | Drives both dispatchers |

Pools use `AbortPolicy`; callers log executor saturation and leave queued work in the database for later polling. `PipelineExecutorConfig.gracefulShutdown` waits up to 30 seconds for each pool, then calls `shutdownNow`; interruption also forces shutdown and restores the interrupt flag.

Pipeline execution retries are not a general retry policy. A queued run is attempted once and becomes FAILED on an uncaught runtime error. A process restart requeues RUNNING jobs, and the rerun begins at discovery rather than resuming a stored stage checkpoint. Company/lead upserts and join-set semantics reduce duplicate rows, but restart can repeat scraping/provider costs and add another qualification attempt.

RAG jobs have explicit attempts, `next_attempt_at`, stale-running timeout (default 300 seconds), retryability classification and a bounded attempt count (default 3). Pending dispatch, stale recovery, and startup recovery each process at most 100 rows per query; startup recovery is not an unbounded sweep. A job has no per-attempt heartbeat while the embedding work is running.

There is no pipeline cancellation endpoint, no user-driven stop signal, no broker/dead-letter queue, and no scheduled cleanup/retention job. Aborting an HTTP poll or navigating away only cancels the browser request.

### Asynchronous lifecycle

```mermaid
flowchart TD
    SUB["POST run"] --> DBQ[("search_runs: QUEUED")]
    POLL["Scheduled dispatcher poll"] --> IDS["Oldest queued IDs"]
    IDS --> BOUND{"pipeline pool accepts?"}
    BOUND -->|No| DBQ
    BOUND -->|Yes| CLAIM["Conditional DB claim"]
    CLAIM --> RUN["RUNNING: discovery + company work"]
    RUN --> RAGEN{"RAG enabled and eligible evidence?"}
    RAGEN -->|No| COMPLETE["Persist pipeline terminal status"]
    RAGEN -->|Yes| JOB[("rag_indexing_jobs: PENDING")]
    JOB --> RPOLL["RAG poll + stale recovery"]
    RPOLL --> RBOUND{"RAG pool accepts?"}
    RBOUND -->|No| JOB
    RBOUND -->|Yes| RCLAIM["Lock/claim: RUNNING + attempts"]
    RCLAIM --> EMBED["Chunk + provider embeddings"]
    EMBED -->|success| DONE["Replace chunks, mark COMPLETED"]
    EMBED -->|retryable and attempts remain| RETRY["PENDING at next_attempt_at"]
    EMBED -->|permanent / exhausted| FAILED["FAILED with sanitized error"]
    RETRY --> RPOLL
    DONE --> RSTATUS["Reconcile run RAG counters/status"]
    FAILED --> RSTATUS
    COMPLETE --> API["Frontend polls run status"]
    RSTATUS --> API
    STARTUP["ApplicationReadyEvent"] --> RECOVER["Requeue RUNNING pipeline/RAG work"]
    RECOVER --> POLL
    RECOVER --> RPOLL
```

### Concurrency/recovery risks evident in code

- Startup recovery updates **every** database row in `RUNNING` to `QUEUED`/`PENDING`, without a worker lease or instance ownership. In a multi-instance deployment, adding/restarting one node can requeue work still executing on another. Conditional claim prevents two simultaneous successful claims only until that unconditional reset occurs.
- Company work has a separate bounded pool. A run can submit up to the configured verified-company count for research and qualification; simultaneous runs can exceed the company pool's queue capacity. Rejection during `CompletableFuture.supplyAsync` can escape to the run-level failure handler.
- Per-owner locking in company persistence reduces same-user write races but can serialize unrelated company writes for that user.
- RAG stale recovery uses `updated_at` set on claim and no heartbeat; sufficiently long provider work can be considered stale while still running and be retried by another worker.
- AI result version allocation is read-then-write; simultaneous same-type requests for one lead can collide on `uk_ai_result_version`.
- `RateLimitingFilter` retains a map entry per IP/path key indefinitely. Scraper robots caches, locks and host limiters also use unbounded concurrent maps keyed by encountered origins/domains.
- Frontend polling and run display are not a backend cancellation mechanism.

## 9. External integrations

| Integration | Purpose/configuration | Invocation and failure behavior |
|---|---|---|
| Serper (`google.serper.dev`) | Web search for initial discovery and website resolution. `leadscout.search.serper-api-key`, max results and attempt count. | `CompanySearchService.search` POST with `X-API-KEY`. Missing key, 401/403, 429 and other non-2xx produce explicit `IllegalStateException`. Although a retry count is configured, that exception branch is rethrown immediately; transport/other exceptions pass through the retry loop. |
| Public company sites | Company/listing discovery and research. Timeout, max response bytes, page count, retries, host delay and discovery budgets configurable. | Apache HttpClient 5 with automatic redirects disabled; scraper manually validates each redirect and destination. Jsoup parses accepted HTML. Scraping status/error is stored on `companies`. |
| `robots.txt` | Crawling-permission check before each page request. | One-hour per-origin cache; user agent `LeadScoutAI/1.0`. HTTP 404/410 allow all; other 4xx and 5xx are denied/failed; denied page yields `DISALLOWED`. Robots redirects are bounded and destination-checked. This is implemented policy logic, not a guarantee about all site terms or live policy interpretation. |
| Gemini API | Native Gemini chat JSON and embedding implementation. Provider/model/key/base URL settings use `leadscout.llm.*` and `leadscout.embedding.*`. | `GeminiProvider` requests `generateContent` and `embedContent`; checks response shape and vector validity; provider registry applies retries/circuit breaker. |
| OpenAI-compatible API | Chat Completions and embeddings for OpenAI or compatible endpoints. | `OpenAiCompatibleProvider` calls `/chat/completions` and `/embeddings`; the runtime compatibility of arbitrary vendor APIs is not statically verifiable. |
| PostgreSQL | Default runtime database; `DB_*` environment variables and HikariCP. | Dedicated Flyway migration; app integration tests use PostgreSQL Testcontainers. |
| H2 | Test-scoped only; no runtime profile or driver dependency. | H2-specific Flyway fixtures are used by compatibility tests. |
| MySQL | Legacy optional `mysql` profile (`application-mysql.properties`), MySQL connector and Flyway MySQL module. | Historical MySQL-specific migration location retained without edits. |
| Google Fonts | Browser-side typography and Material Symbols from `frontend/index.html`. | Browser downloads fonts/styles from Google CDN; it is not proxied by the backend. |
| Spring Actuator | Backend health/info | Only `health,info` are exposed through the management web exposure setting; no metrics endpoint/exporter is configured here. |

No email sender, CRM sync, contact enrichment API, queue broker, cache service, or external vector database was found in the active source.

### Scraping safety and robots behavior

`WebsiteScraperService` rejects non-HTTP(S), user-info, invalid ports and local hostnames. It resolves hostnames and rejects non-public IPv4/IPv6 ranges; the custom Apache DNS resolver repeats the public-address check at request time. Every redirect is revalidated, HTTP downgrade from HTTPS is blocked, redirect chains are capped at five, response bytes are bounded, and only HTML/XHTML is parsed. Related-page traversal is same-origin and limited to relevant links/common company paths, subject to per-call page limits. Per-domain requests are throttled.

These controls reduce SSRF and runaway crawling risks. They do not establish complete legal/terms compliance, and static code review cannot prove behavior for all DNS/proxy/network environments.

## 10. Observability and status tracking

- **HTTP logs:** `StructuredRequestLoggingFilter` creates an `X-Request-Id`; structured console format is configured as logstash. Request logs include method, URI, status and duration.
- **Pipeline logs:** `PipelineService` emits structured events and `PipelineLoggingService.record` persists stage, level, run ID, optional company ID, message and duration in `pipeline_execution_logs` under `REQUIRES_NEW`. `PipelineFailureDiagnostics` sanitizes common secret-shaped substrings, truncates messages and extracts SQL/HTTP failure categories.
- **Run metrics:** `SearchRun` persists counts for rejection, new/reused companies, research, evidence, qualification, RAG and duration. Run summaries derive success/failure counts from metrics/logs.
- **Agent logs:** `AgentExecutionPersistenceService` writes RUNNING/SUCCESS/FAILED rows for analysis, strategy and outreach, independently of pipeline logs.
- **Provider logs:** provider adapters log operation, provider/model, duration, response token usage if supplied, HTTP status/category on failure. Prompt and full evidence payloads are not intentionally written as structured event fields by these adapters.
- **Monitoring UI:** `Monitoring.tsx` loads recent runs, polls active runs and RAG jobs, fetches selected run logs, and displays persisted counters. This is application-state monitoring, not a metrics/time-series system.
- **Actuator:** health and info only; no custom Micrometer counters, tracing exporter, dashboards or alert rules were found.

**Correlation gap:** the pipeline worker thread sets `MDC.runId`, but `PipelineService` submits research and qualification work to `companyWorkExecutor` without a task decorator or explicit MDC propagation. `PipelineLoggingService.record` requires `MDC.runId`; thus per-company stage logs invoked from those executor tasks may not be persisted with the run, and qualification log fields can lack a pipeline ID. Run-thread events remain correlated.

## 11. Architectural assessment

### Strengths

- Clear Spring controller/service/repository boundaries and constructor injection.
- Owner-scoped data queries are used for lead/run operations; company and lead persistence has database uniqueness constraints.
- Pipeline work is durable at the run/job level instead of living only in HTTP request memory.
- Queue claims use conditional database updates/locks; executors are bounded and shutdown is handled.
- Discovery, qualification, scraping and AI responses have explicit validation/budgets; errors are surfaced through statuses and persisted logs.
- Scraper has meaningful SSRF protections, manual redirect validation, response/page limits, robots checks and host throttling.
- Qualification evidence and AI outputs are stored with version/context/citation data; outreach remains a review-only draft.
- PostgreSQL is the default runtime database, and JPA is set to validate rather than silently create schema; H2 is test-scoped.
- RAG jobs are profile/fingerprint deduplicated and retryable; embedding profile prevents incompatible vectors from being mixed.

### Flaws, tight coupling and scaling limits

1. **Discovery metric semantics:** `discoveredCount` records source-result count, not verified candidate count. Listing extraction may produce multiple companies per source, so monitoring/progress can be misleading.
2. **Monolithic orchestration:** `PipelineService` coordinates discovery, concurrent futures, persistence, qualification, RAG eligibility, status metrics and logging. This makes the pipeline a broad change surface.
3. **Local-only queue coordination:** durable DB state helps restart recovery, but no lease/owner fencing exists. Startup requeue-all can duplicate active runs/jobs across multiple application instances.
4. **No pipeline checkpoint/cancel:** restart replays from discovery; user can only stop polling. Runs can repeat scraping/LLM cost; no terminal cancellation path exists.
5. **RAG scalability:** embeddings are JSON text in relational rows, retrieved by scanning all chunks for a company and computing cosine similarities in JVM memory. It is not indexed vector search and will not scale like a vector database.
6. **Resource growth:** in-memory rate-limit keys and scraper origin caches/locks/limiters are never evicted. Long-lived processes exposed to many unique IP/path/domain keys can retain them.
7. **Executor/MDC gap:** worker tasks lose `runId` MDC, weakening durable trace correlation. Concurrent runs can saturate the shared company executor and fail through rejection.
8. **Provider coupling/configuration:** one registry circuit breaker per provider aggregates chat and embedding failures across models. Provider integrations require a provider-specific compatible base URL and model; `RagService.isEnabled` checks only for a nonblank API key, not full model/provider validity.
9. **AI operation latency and race:** AI workflows are synchronous HTTP calls with multiple sequential provider requests. Concurrent same-lead requests can race version assignment.
10. **Read-path scaling:** `GET /api/leads` is unpaged and used by Analytics and generic workspaces; `DashboardService` loads all owner leads and aggregates in JVM memory. `/page` exists and is used by the dedicated lead list.
11. **Independent, non-normalized state:** statuses are strings; pipeline log and agent log IDs are not all foreign-key constrained. Some metrics are stored on the run and later reconciled from RAG job rows.
12. **Deployment configuration gap:** CORS permits only local Vite origins; production browser origin configuration is not present in source. No Docker/Compose, Kubernetes or CI deployment manifests were found in the inspected project roots.
13. **UI scope mismatch:** Campaigns, Research and Network are lead-backed generic workspaces rather than dedicated domain models. Signals and Opportunities are simple HOT/WARM lead filters. Settings is a placeholder. These route labels should not be interpreted as implemented CRM subsystems.
14. **Partial-run UX:** backend returns a terminal partial status with result records, but `Pipeline.tsx` treats every terminal status except `COMPLETED` as an error and does not navigate to the results list.
15. **Live PostgreSQL deployment remains unverified:** PostgreSQL 17 Testcontainers validate Flyway and the application persistence flows, but credentials for the local Docker PostgreSQL instance are not configured, so startup against that specific database was not confirmed.

### Security risks

- **Credential defaults in source:** `application.properties` contains non-empty credential-like defaults for external search/model configuration, in addition to environment-variable overrides. Treat any real embedded credential as exposed and rotate/revoke it; this document intentionally does not reproduce secret values. The `.env.example` correctly uses blanks/placeholders.
- **JWT fallback:** the default JWT signing secret is explicitly a development placeholder. Production must supply an adequate secret through configuration.
- **Browser token storage:** JWT in `localStorage` is readable by same-origin JavaScript and therefore exposed if an XSS vulnerability is introduced. No CSP or other frontend security headers were identified in the inspected source.
- **In-memory security state:** token revocation and rate limiting are per process, not shared or durable. Revocation does not carry across restarts/instances; rate limits can be bypassed by distributing requests and the key map is unbounded.
- **Rate limit identity:** the filter keys by remote address and URI, despite the implementation audit wording “per-client/per-route”; behind a proxy, correctness depends on how `getRemoteAddr()` is configured. There is no proxy-forwarded identity handling in this filter.
- **CORS:** only the two local development origins are accepted; production deployment requires a deliberate allowed-origin configuration.
- **Roles:** user role is placed in the security context but no role-based authorization is applied to API operations.
- **CSV export:** fields are quoted and quotes doubled, but cells are not neutralized for spreadsheet formula prefixes. Company data can originate from external pages/search results; spreadsheet formula injection should be considered when users open exports in spreadsheet tools.
- **Third-party data flow:** qualification context and scraped evidence are sent to whichever external model provider is configured. This is a product/data-governance boundary; no provider retention controls or redaction layer were found.
- **LLM output:** strict shape/citation validation lowers malformed/unsupported-output risk, but citation membership is not proof that a claim is true or that the source is trustworthy.

### Implemented, partial, missing, and unused behavior

| Capability | Assessment |
|---|---|
| User registration/login/JWT auth and owner-scoped lead/run API | Implemented; revocation is in-memory |
| Local semantic company discovery | **Missing**; no local semantic/company-index discovery call was found |
| Serper-based company discovery | Implemented, configured externally; constrained results and budgets |
| Candidate classification/extraction with LLM fallback | Partial/optional; only unknown source classification and empty structured listing extraction use the model |
| Company de-duplication | Implemented by normalized official domain per user, with DB unique constraint; search URLs also deduplicated |
| Public-site scrape, robots policy, DNS/redirect checks | Implemented with bounded crawling; real remote site behavior is not runtime-verified |
| Evidence extraction and storage | Implemented with Jsoup heuristics and JSON qualification evidence |
| AI qualification and deterministic score/category | Implemented, but requires configured LLM and user qualification context |
| AI analysis/strategy/outreach | Implemented as explicit lead actions; not part of the discovery pipeline |
| Asynchronous RAG indexing | Implemented with durable jobs/retry; requires embedding credentials/model |
| RAG retrieval | Implemented as per-company brute-force cosine similarity over stored JSON vectors |
| Email sending | Missing; draft approval status does not send mail |
| Campaign/contact/network entity/API | Missing; campaign/network pages are generic lead-backed views |
| Metrics/time-series monitoring | Missing; monitoring page shows DB run/log/job state, not telemetry metrics |
| `SearchResponse` DTO | Declared in `ApiDtos` but no active controller returns it |
| `WorkspacePage` special `title === "Monitoring"` rendering | Unused by the active route; `/monitoring` uses `Monitoring.tsx` |
| Frontend scaffold assets/styles | `App.css`, `assets/react.svg`, `assets/vite.svg` remain but are not imported/referenced by active application code |

## 12. Documentation cross-check and unresolved verification

- Root `README.md` broadly matches the current app structure, API paths, provider options, queue and RAG design. The implementation confirms the listed database-backed pipeline queue, separate RAG queue, evidence qualification, prompt versioning, and manual outreach-review workflow.
- Root README says keys should come from environment variables, but the current `application.properties` also includes non-empty credential-like defaults; the code, not the documentation statement, is authoritative for this finding.
- The implementation audit at `documentation/IMPLEMENTATION_AUDIT.md` is stale in specific areas: its “add factor-level persisted breakdown” and “persist structured strategy” items are already present through `LeadQualification.breakdownJson` and versioned `AiAgentResult` storage; its rate-limit description says per-client/per-route, while the filter keys by remote address and URI.
- `frontend/README.md` is the default React/Vite template guide, not a LeadScout product guide.
- `backend/lead-scout/repomix-backend.md` and root `repomix-frontend.md` are generated snapshots and contain route/controller representations that differ from the active source. They should not be treated as source-of-truth architecture.
- PostgreSQL Flyway, Hibernate validation, authentication, pipeline persistence, and RAG vector retrieval were exercised against PostgreSQL Testcontainers. The local PostgreSQL 18.7 database was also bootstrapped from an empty schema, and the application returned a healthy response on port 8080. No live HTTP provider, external website, MySQL server, browser session, or production deployment was exercised. Static analysis cannot verify quota behavior, model JSON compatibility, actual CORS ingress, production secret injection, scheduler thread behavior in deployment, or remote-site robots responses.

## 13. Useful source navigation

| Concern | Main source files |
|---|---|
| Application bootstrap | `backend/lead-scout/src/main/java/com/major/lead_scout/LeadScoutApplication.java` |
| API routes / DTOs | `backend/lead-scout/src/main/java/com/major/lead_scout/controller/`; `backend/lead-scout/src/main/java/com/major/lead_scout/dto/ApiDtos.java` |
| Pipeline orchestrator and persistence | `backend/lead-scout/src/main/java/com/major/lead_scout/service/PipelineService.java`; `PipelinePersistenceService.java`; `PipelineQueueDispatcher.java` |
| Discovery / validation | `CompanyDiscoveryService.java`; `CompanySearchService.java`; `CandidateValidationService.java`; `DiscoverySourceClassifier.java` |
| Scraping and robots | `backend/lead-scout/src/main/java/com/major/lead_scout/service/WebsiteScraperService.java` |
| Qualification | `backend/lead-scout/src/main/java/com/major/lead_scout/service/LeadQualificationService.java` |
| Provider abstraction | `backend/lead-scout/src/main/java/com/major/lead_scout/service/llm/` |
| AI prompts/validation/orchestration | `PromptTemplateService.java`; `AiOutputValidator.java`; `AiAgentService.java`; `AiWorkflowOrchestrator.java`; `src/main/resources/prompts/v1/` |
| RAG | `RagService.java`; `RagChunker.java`; `RagChunkPersistenceService.java`; `RagIndexingQueueService.java`; `RagIndexingDispatcher.java`; `RagIndexingWorker.java` |
| Security and logs | `security/`; `config/StructuredRequestLoggingFilter.java`; `PipelineLoggingService.java`; `exception/ApiExceptionHandler.java` |
| Entities and migrations | `entity/`; `src/main/resources/db/migration/`; `src/main/resources/db/migration-h2/`; `src/main/java/db/migration/V14__backfill_rag_indexing_status.java` |
| Frontend route/auth/API | `frontend/src/App.tsx`; `auth.tsx`; `api.ts`; `components/AppShell.tsx` |
| Frontend pipeline and monitoring | `frontend/src/pages/Pipeline.tsx`; `Monitoring.tsx` |
