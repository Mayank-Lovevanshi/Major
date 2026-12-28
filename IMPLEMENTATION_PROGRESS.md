# LeadScout-AI Implementation Progress

## Current status
- Current phase: PostgreSQL migration and local verification complete
- Current task: PostgreSQL is the default runtime database; H2 is test-scoped only
- Overall status: Flyway V1 and Hibernate validation pass on local PostgreSQL; backend tests pass

## Original requirement
- Phase 1 requires a concurrency-safe RAG completion reconciliation mechanism and accurate backend/frontend pipeline metrics.
- Pipeline completion must remain independent from asynchronous RAG indexing.
- RAG queued, running, successful, failed, and skipped counts must be observable and persisted.

## Implementation status
- Added persisted `ragRunningCount` and `ragIndexingStatus` fields to search-run metrics.
- Added a V13 migration for MySQL.
- Added pipeline metric reconciliation from persisted `RagIndexingJob` outcomes.
- RAG completion and failure now trigger reconciliation for the associated pipeline run.
- Reused completed, pending, and running jobs are associated with the requesting pipeline run.
- Pipeline terminal status no longer treats RAG failures as discovery/qualification pipeline failures.
- Frontend pipeline polling keeps active RAG indexing observable and does not navigate until indexing is terminal.
- Frontend monitoring displays queued, running, successful, failed, and skipped RAG counts.
- Phase 1 reconciliation guards duplicate completion/failure notifications.
- RAG complete/fail transitions reject stale terminal-state transitions.
- RAG stale and application-restart recovery requeue interrupted work and reconcile pipeline metrics.
- RAG dispatcher recovers interrupted jobs on ApplicationReady and dispatches pending work.
- RAG executors use bounded queues and a graceful 30-second shutdown/interrupt lifecycle.
- Concurrent claim behavior is protected by pessimistic database locking and RUNNING status transition.
- RAG and pipeline executors now use bounded ArrayBlockingQueue-backed thread pools.
- RAG dispatcher and pipeline executors have graceful shutdown handling.
- Company research and qualification tasks use the bounded company-work executor.
- Reconciliation is idempotent for duplicate completion/failure notifications.
- Existing owner-scoped RAG chunk and job repositories remain owner isolated.

## Completed requirements
- Phase 1 RAG reconciliation and indexing lifecycle edge cases.
- Atomic RAG job claiming via pessimistic database locking and RUNNING transition.
- Duplicate RAG job execution prevention across workers and in-process dispatcher submissions.
- Stale RUNNING job recovery and application-restart recovery.
- Bounded RAG/pipeline/company executors and rejection-safe dispatcher behavior.
- Retry limits, exponential backoff, and transient/permanent failure classification.
- Application shutdown lifecycle for bounded executors.
- Job recovery after restart and duplicate/completed job handling.
- Indexing enqueue occurs after company persistence transaction completion.
- Duplicate indexing job submission prevention for one company/embedding profile.
- Bounded concurrent company research and qualification execution.
- V13 was added without modifying previously applied migrations V1-V12.
- Executor saturation, graceful shutdown, and concurrent RAG completion coverage were added.
- V1-V13 migration structure and H2 application startup were reviewed and verified.

## Confirmed defects and fixes
- Duplicate completion/failure notifications could overwrite terminal state; fixed by rejecting late transitions and making completion idempotent.
- Recovered stale jobs did not reconcile pipeline counters; fixed by reconciliation after stale/restart recovery.
- Application restart recovered only stale jobs after a timeout; fixed by ApplicationReady recovery of RUNNING jobs.
- Monitoring could leave RAG polling active because it depended on a stale active-job snapshot; existing terminal-status dependency is preserved and polling continues only while PENDING/RUNNING jobs exist.
- Executor shutdown used an unbounded shutdown call; fixed with shutdown, 30-second await, shutdownNow fallback, and interrupt preservation.

## Confirmed root cause
- `PipelineCounters.ragSuccessfulCount` was never populated.
- `RagIndexingQueueService.complete()` changed only the RAG job entity.
- Pipeline completion applied in-memory counters without reloading persisted RAG outcomes.
- The frontend navigated away when the main pipeline completed, even when indexing remained active.

## Modified files
- `backend/lead-scout/src/main/java/com/major/lead_scout/service/PipelinePersistenceService.java`
- `backend/lead-scout/src/main/java/com/major/lead_scout/service/RagIndexingQueueService.java`
- `backend/lead-scout/src/main/java/com/major/lead_scout/service/RagIndexingDispatcher.java`
- `backend/lead-scout/src/main/java/com/major/lead_scout/service/PipelineService.java`
- `backend/lead-scout/src/main/java/com/major/lead_scout/config/PipelineExecutorConfig.java`
- `backend/lead-scout/src/main/java/com/major/lead_scout/entity/SearchRun.java`
- `backend/lead-scout/src/main/java/com/major/lead_scout/entity/PipelineMetrics.java`
- `backend/lead-scout/src/main/java/com/major/lead_scout/dto/ApiDtos.java`
- `backend/lead-scout/src/main/java/com/major/lead_scout/repository/RagIndexingJobRepository.java`
- `backend/lead-scout/src/main/java/com/major/lead_scout/repository/SearchRunRepository.java`
- `backend/lead-scout/src/main/resources/db/migration/V13__add_rag_running_and_indexing_status.sql`
- `frontend/src/pages/Pipeline.tsx`
- `frontend/src/pages/Monitoring.tsx`
- `backend/lead-scout/src/test/java/com/major/lead_scout/service/RagIndexingQueueServiceTest.java`
- `backend/lead-scout/src/test/java/com/major/lead_scout/LeadScoutApplicationTests.java`
- Relevant backend/frontend tests

## Architectural decisions
- Persist RAG outcome state on `RagIndexingJob`; derive pipeline RAG counters from those records.
- Use a pessimistic database lock on the search run during reconciliation.
- Keep qualification/discovery pipeline status separate from asynchronous indexing status.
- Preserve API compatibility by adding a compatibility constructor for existing `PipelineMetricsResponse` callers.

## Database changes
- V13 adds `rag_running_count` and `rag_indexing_status` to `search_runs`.
- No previously applied migration is modified.

## Test results
- Backend full suite passes: 120 tests, 0 failures, 0 errors, 0 skipped.
- Backend targeted executor and RAG tests pass: `ExecutorSaturationTest`, `RagIndexingQueueServiceTest`, `RagIndexingWorkerTest`, `PipelinePersistenceServiceTest`, and H2 application tests.
- Frontend suite passes: 17 tests.
- Frontend production build passes.
- Added reconciliation and successful-worker unit coverage.
- Added H2 coverage for concurrent RAG claim execution and owner-scoped repeated queue submission.
- Added unit coverage for duplicate completion/failure notifications and application-restart recovery.
- Docker was available for ephemeral PostgreSQL 17 Testcontainers; the existing `my-postgres` container is now running and port 5432 is reachable.
- H2-specific checks are isolated and are not proof of PostgreSQL compatibility; PostgreSQL behavior is covered by Testcontainers.

## Remaining work
- Pending external validation: startup and data verification against the user's existing PostgreSQL instance.
- Pending external validation: live Serper, OpenAI-compatible, and embedding-provider verification when credentials and network access are available.

## Phase 1/2 validation progress
- Added explicit RAG and pipeline executor-saturation tests.
- Added bounded-queue and graceful-shutdown configuration coverage.
- Added H2 concurrent RAG completion-versus-failure terminal-state coverage.
- Fixed `RagIndexingDispatcher.recoverInterruptedJobs()` so application-restart recovery is registered at the class level instead of nested inside `dispatchPending()`.

## Phase 3 verification
- H2 RAG persistence, owner isolation, idempotent queue submission, chunk deduplication, concurrent claims, concurrent terminal updates, and large embedding payload coverage pass.
- Embedding dimension validation and stored-vector integrity checks are covered by `RagServiceTest`.
- Transaction rollback/recovery behavior is covered by application and queue-service tests.
- V12/V13 persisted job and pipeline RAG metric structures remain consistent with entities and repositories.
- No migration edits were made to V1-V13.

## Phase 4 verification
- Qualification evidence/threshold/provider-failure coverage: 13 tests passing.
- Website, private-address, robots, media, size, and transient-failure coverage: 7 tests passing.
- Discovery candidate validation: 4 tests passing.
- Pipeline logging, rollback survival, and owner isolation coverage passes.

## Phase 5 verification
- Reviewed V1-V13 end-to-end for entity/table consistency.
- H2 Flyway startup successfully applied V1-V13 and the application context loaded.
- The active application now targets PostgreSQL; the previous MySQL-specific migration history remains unchanged and is not used by the default profile.

## Final validation
- Backend: 120 tests, 0 failures, 0 errors, 0 skipped.
- Frontend: 17 tests, 0 failures.
- Frontend production build: passed.
- Frontend lint: passed with one existing Fast Refresh warning in `src/auth.tsx`.
- Available end-to-end coverage: no Playwright/Cypress/e2e script or configuration is present.

## Blockers
- The existing PostgreSQL container is now running and localhost:5432 is reachable, but DB_* values are unset; actual-instance startup and import were not performed.
- The H2 file is actively held by the existing backend; its schema history and row counts were not inspected.
- Live provider credentials and network access have not been provided or verified.
- No Playwright, Cypress, or other e2e runner configuration is available.

## Exact next task
- Configure DB_* values in the ignored root `.env` and authorize the live Flyway migration and H2 import before either is run.

## Company discovery pipeline implementation (2026-12-27)

**Status:** Complete; backend validation passed.

- Added deterministic source classification for official, directory, startup-listing, news, social, irrelevant, and unknown results; unknown Serper sources must be identified by the bounded LLM fallback or are rejected.
- Reused the existing scraper for listing/article extraction and company-site verification. Robots access denials fail closed; the existing missing-robots behavior for 404/410 remains.
- Added structured HTML/JSON-LD extraction with evidence checks and schema-validated LLM fallback. Official sites are taken from source links first, then resolved with bounded Serper searches and content identity checks.
- Normalized/deduplicated verified company domains; persistence reuses owner-scoped company records and saves only extracted industry/location.
- Restricted RAG indexing to successful website evidence from the matching official company domain. Listing/news citations remain available to the qualification stage.
- Added configurable limits for Serper retries/results, source pages, total scraped pages, scrape requests, website resolution searches, LLM calls, and verified companies.

**Validation:** `mvn -q test` passed: 103 tests, 0 failures, 0 errors. Live Serper/LLM providers and external MySQL were not exercised.

**Changed for this task:** `CompanySearchService.java`, `CompanyDiscoveryService.java`, `DiscoverySourceClassifier.java`, `PipelineService.java`, `PipelinePersistenceService.java`, `WebsiteScraperService.java`, `application.properties`, `CompanyDiscoveryServiceTest.java`, `DiscoverySourceClassifierTest.java`, `PipelineServiceTest.java`, `PipelinePersistenceServiceTest.java`, `WebsiteScraperServiceTest.java`, and `LeadScoutApplicationTests.java`.

## PostgreSQL database migration (2026-12-28)

**Status:** PostgreSQL is the default runtime database. The fresh local
`leadscout` database was bootstrapped with Flyway V1; no H2 data was exported
or imported and no backup was created.

- Added a PostgreSQL-specific V1 baseline for all 12 application tables;
  historical MySQL migrations remain unchanged and are not used by default.
- Configured PostgreSQL through `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`,
  and `DB_PASSWORD`, with HikariCP, Flyway-only schema management, and
  `spring.jpa.hibernate.ddl-auto=validate`.
- Changed RAG large-text entity declarations to portable PostgreSQL `text`.
- Removed the H2 runtime profile and made the H2 dependency test-scoped. H2
  compatibility migrations/configuration remain only for tests.
- Removed the H2-to-PostgreSQL import utility and its import ledger.
- Updated `.env.example`, README, and architecture documentation with
  PostgreSQL setup instructions and the test-only H2 scope.

**Validation:** `./mvnw -q test` passed: 120 tests, 0 failures, 0 errors, and
0 skipped. PostgreSQL 17 Testcontainers tests verify Flyway, Hibernate schema
validation, registration/login, pipeline and qualification persistence, and
RAG vector persistence/retrieval. The local PostgreSQL 18.7 startup applied
Flyway V1 successfully, created all 12 application tables, passed Hibernate
validation, and returned `{"status":"UP"}` from `/actuator/health` on port
8080. The runtime dependency tree includes PostgreSQL and excludes H2.

Live Serper/LLM provider calls and production deployment settings were not
exercised; those require external credentials and are not needed for database
verification.
