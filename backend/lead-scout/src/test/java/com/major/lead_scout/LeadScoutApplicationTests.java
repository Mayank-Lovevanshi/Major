package com.major.lead_scout;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import com.major.lead_scout.dto.ApiDtos.AgentExecutionResponse;
import com.major.lead_scout.dto.ApiDtos.SearchRequest;
import com.major.lead_scout.dto.ApiDtos.StatusRequest;
import com.major.lead_scout.entity.AppUser;
import com.major.lead_scout.entity.Company;
import com.major.lead_scout.entity.AiAgentResult;
import com.major.lead_scout.entity.LeadRecord;
import com.major.lead_scout.entity.RagChunk;
import com.major.lead_scout.entity.RagIndexingJob;
import com.major.lead_scout.entity.PipelineLogLevel;
import com.major.lead_scout.entity.PipelineStage;
import com.major.lead_scout.entity.SearchRun;
import com.major.lead_scout.repository.AppUserRepository;
import com.major.lead_scout.repository.CompanyRepository;
import com.major.lead_scout.repository.LeadRepository;
import com.major.lead_scout.repository.AiAgentResultRepository;
import com.major.lead_scout.repository.RagChunkRepository;
import com.major.lead_scout.repository.RagIndexingJobRepository;
import com.major.lead_scout.repository.SearchRunRepository;
import com.major.lead_scout.security.JwtService;
import com.major.lead_scout.service.CompanySearchService;
import com.major.lead_scout.service.DashboardService;
import com.major.lead_scout.service.AgentExecutionPersistenceService;
import com.major.lead_scout.service.LeadService;
import com.major.lead_scout.service.PipelineService;
import com.major.lead_scout.service.PipelinePersistenceService;
import com.major.lead_scout.service.PipelineLoggingService;
import org.slf4j.MDC;
import com.major.lead_scout.service.RagService;
import com.major.lead_scout.service.RagChunkPersistenceService;
import com.major.lead_scout.service.RagIndexingQueueService;
import com.major.lead_scout.service.ResearchEvidence;
import com.major.lead_scout.service.llm.LlmProviderRegistry;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"leadscout.llm.api-key=test",
		"leadscout.llm.provider=openai-compatible",
		"leadscout.llm.model=test-chat-model",
		"leadscout.embedding.provider=openai-compatible",
		"leadscout.embedding.api-key=test",
		"leadscout.embedding.base-url=http://127.0.0.1:1/v1",
		"leadscout.embedding.model=test-embedding-model",
		"leadscout.research.timeout-ms=250"
})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class LeadScoutApplicationTests {
	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Container
	private static final PostgreSQLContainer<?> POSTGRES =
			new PostgreSQLContainer<>("postgres:17-alpine")
					.withDatabaseName("leadscout")
					.withUsername("leadscout")
					.withPassword("test-password");

	@DynamicPropertySource
	static void configurePostgres(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		registry.add("spring.datasource.username", POSTGRES::getUsername);
		registry.add("spring.datasource.password", POSTGRES::getPassword);
		registry.add("spring.flyway.locations", () -> "classpath:db/migration-postgresql");
	}

	@Autowired
	private JdbcTemplate jdbcTemplate;
	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JwtService jwtService;
	@Autowired
	private RagService ragService;
	@Autowired
	private AppUserRepository users;
	@Autowired
	private CompanyRepository companies;
	@Autowired
	private LeadRepository leads;
	@Autowired
	private AiAgentResultRepository aiAgentResults;
	@Autowired
	private RagChunkRepository ragChunks;
	@Autowired
	private RagIndexingJobRepository ragIndexingJobs;
	@Autowired
	private RagChunkPersistenceService ragChunkPersistence;
	@Autowired
	private RagIndexingQueueService ragIndexingQueue;
	@Autowired
	private PipelineService pipelineService;
	@Autowired
	private LeadService leadService;
	@Autowired
	private DashboardService dashboardService;
	@Autowired
	private AgentExecutionPersistenceService agentExecutionPersistence;
	@Autowired
	private PipelinePersistenceService pipelinePersistence;
	@Autowired
	private PipelineLoggingService pipelineLogging;
	@Autowired
	private SearchRunRepository searchRuns;
	@Autowired
	private PlatformTransactionManager transactionManager;

	@Test
	void contextLoads() {
	}

	@Test
	void applicationUsesPostgresAndMigratesTheCurrentSchema() {
		assertTrue(jdbcTemplate.queryForObject("SELECT version() LIKE 'PostgreSQL%'", Boolean.class));
		assertEquals(12, jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM information_schema.tables
				WHERE table_schema = 'public'
				  AND table_name IN ('users', 'companies', 'leads', 'search_runs',
				      'search_run_leads', 'lead_qualifications', 'outreach_drafts',
				      'ai_agent_results', 'rag_chunks', 'rag_indexing_jobs',
				      'pipeline_execution_logs', 'agent_execution_logs')
				""", Integer.class));
	}

	@Test
	void registrationLoginAndAuthenticatedProfileUsePostgres() throws Exception {
		String email = "postgres-auth-" + UUID.randomUUID() + "@example.test";
		String registration = """
				{"fullName":"Postgres User","email":"%s","password":"test-password-123"}
				""".formatted(email);
		MvcResult registered = mockMvc.perform(post("/api/auth/register")
						.contentType(APPLICATION_JSON)
						.content(registration))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.user.email").value(email))
				.andReturn();

		String login = """
				{"email":"%s","password":"test-password-123"}
				""".formatted(email);
		MvcResult loggedIn = mockMvc.perform(post("/api/auth/login")
						.contentType(APPLICATION_JSON)
						.content(login))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.user.email").value(email))
				.andReturn();
		String token = JSON.readTree(loggedIn.getResponse().getContentAsString())
				.get("token").textValue();

		mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value(email));
		assertTrue(JSON.readTree(registered.getResponse().getContentAsString()).has("token"));
	}

	@Test
	void freshSearchRunsPersistTheInitialRagStatusAndInterruptedRunsCanBeRecovered() {
		AppUser owner = users.save(new AppUser("Recovery Test",
				UUID.randomUUID() + "@leadscout.local", "test-hash"));
		SearchRun run = new SearchRun(owner, "Startup recovery", null, null, null);

		assertEquals("SKIPPED", run.getRagIndexingStatus());
		run.setStatus("RUNNING");
		run = searchRuns.saveAndFlush(run);

		pipelinePersistence.requeueInterruptedRuns();

		assertEquals("QUEUED", searchRuns.findById(run.getId()).orElseThrow().getStatus());
		assertEquals("SKIPPED", searchRuns.findById(run.getId()).orElseThrow().getRagIndexingStatus());
	}

	@Test
	void jwtRoundTripAndValidation() {
		String token = jwtService.generateToken("maya.lin@leadscout.local");
		assertTrue(jwtService.isValid(token));
		assertEquals("maya.lin@leadscout.local", jwtService.extractEmail(token));
	}

	@Test
	void serperRequiresExplicitApiKey() {
		CompanySearchService search = new CompanySearchService("", 1000, 10);
		IllegalStateException exception = org.junit.jupiter.api.Assertions.assertThrows(
				IllegalStateException.class,
				() -> search.search("logistics", "software", "United States"));
		assertTrue(exception.getMessage().contains("SERPER_API_KEY"));
	}

	@Test
	void serperValidatesHttpUrls() {
		CompanySearchService search = new CompanySearchService("test", 1000, 10);
		assertTrue(search.isValidUrl("https://example.com"));
		assertTrue(!search.isValidUrl("javascript:alert(1)"));
	}

	@Test
	void ragIndexFailureDoesNotMarkCallerTransactionRollbackOnly() {
		TransactionTemplate transaction = new TransactionTemplate(transactionManager);

		assertDoesNotThrow(() -> transaction.execute(status -> {
			String email = UUID.randomUUID() + "@leadscout.local";
			AppUser owner = users.save(new AppUser("Test User", email, "test-hash"));
			Company company = new Company(owner, "Test Company", "test.example");
			company.setDescription("A description that requires embedding.");
			companies.save(company);

			assertThrows(IllegalStateException.class, () -> ragService.indexCompany(company));
			return null;
		}));
	}

	@Test
	void failedExecutionStatusesSurviveCallerRollback() {
		String email = UUID.randomUUID() + "@leadscout.local";
		AppUser owner = users.save(new AppUser("Execution Test", email, "test-hash"));
		var authentication = UsernamePasswordAuthenticationToken.authenticated(email, null, List.of());
		var queued = pipelineService.submit(authentication,
				new SearchRequest("Execution test", "Technology", "Pune", "https://example.com"));
		TransactionTemplate transaction = new TransactionTemplate(transactionManager);

		assertDoesNotThrow(() -> transaction.execute(status -> {
			pipelinePersistence.fail(queued.runId(), "Pipeline execution failed");
			status.setRollbackOnly();
			return null;
		}));
		assertEquals("FAILED", pipelineService.status(email, queued.runId()).status());

		Long logId = transaction.execute(status -> {
			Long id = agentExecutionPersistence.start(owner.getId(), "company-analysis", null);
			agentExecutionPersistence.fail(id, "Agent execution failed");
			status.setRollbackOnly();
			return id;
		});
		List<?> executions = (List<?>) dashboardService.get(email).get("agentExecutions");
		assertTrue(executions.stream().anyMatch(execution ->
				execution instanceof AgentExecutionResponse response
						&& response.id().equals(logId)
						&& "FAILED".equals(response.status())));
	}

	@Test
	void pipelineExecutionLogsSurviveRollbackAndAreOwnerScoped() {
		String ownerEmail = UUID.randomUUID() + "@leadscout.local";
		String otherEmail = UUID.randomUUID() + "@leadscout.local";
		AppUser owner = users.save(new AppUser("Log Owner", ownerEmail, "test-hash"));
		users.save(new AppUser("Other Owner", otherEmail, "test-hash"));
		SearchRun run = new SearchRun(owner, "Logging test", null, null, null);
		run.setStatus("COMPLETED");
		run.setStage("COMPLETED");
		run.setDiscoveredCount(1);
		run.setProcessedCount(1);
		run = searchRuns.save(run);
		Long runId = run.getId();
		TransactionTemplate transaction = new TransactionTemplate(transactionManager);

		assertDoesNotThrow(() -> transaction.execute(status -> {
			MDC.put("runId", runId.toString());
			try {
				pipelineLogging.record(404L, PipelineStage.EXTRACTION, PipelineLogLevel.WARN,
						"Website extraction failed", 125L);
				status.setRollbackOnly();
			} finally {
				MDC.remove("runId");
			}
			return null;
		}));

		var logs = pipelineLogging.getLogs(ownerEmail, runId, PipelineLogLevel.WARN, 10);
		assertEquals(1, logs.size());
		assertEquals(404L, logs.getFirst().companyId());
		assertEquals(125L, logs.getFirst().durationMs());
		var summary = pipelineLogging.listRuns(ownerEmail).getFirst();
		assertEquals(0, summary.successfulCount());
		assertEquals(1, summary.failedCount());
		assertThrows(IllegalArgumentException.class,
				() -> pipelineLogging.getLogs(otherEmail, runId, null, 10));
	}

	@Test
	void pipelinePersistsLeadWhenPrivateWebsiteIsBlocked() throws InterruptedException {
			String email = UUID.randomUUID() + "@leadscout.local";
			AppUser owner = users.save(new AppUser("Pipeline Test", email, "test-hash"));
			var authentication = UsernamePasswordAuthenticationToken.authenticated(email, null, List.of());
			String targetUrl = "http://127.0.0.1/bakery";

			var queued = pipelineService.submit(authentication,
					new SearchRequest("Bakery", "Bakery Shop", "Pune", targetUrl));
			assertTrue(queued.runId() != null);

			long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
			var response = pipelineService.status(email, queued.runId());
			while (!isTerminal(response.status())
					&& System.nanoTime() < deadline) {
				Thread.sleep(25);
				response = pipelineService.status(email, queued.runId());
			}
			assertEquals("FAILED", response.status());
			assertEquals(1, response.discoveredCount());
			assertEquals(1, response.leads().size());
			assertEquals(1, leads.findByOwnerOrderByScoreDescCreatedAtDesc(owner).size());
			assertEquals(0, ragIndexingJobs.countByOwner_Id(owner.getId()));

			var originalLead = response.leads().getFirst();
			assertEquals("BLOCKED", originalLead.scrapingStatus());
			assertTrue(originalLead.scrapingError().contains("non-public network address"));
			assertEquals("INSUFFICIENT_DATA", originalLead.qualificationStatus());
			assertNull(originalLead.score());
			assertNull(originalLead.category());
			assertNull(originalLead.industry());
			assertNull(originalLead.location());
			assertNull(companies.findByOwnerAndDomainIgnoreCase(owner, "127.0.0.1")
					.orElseThrow().getIndustry());
			assertNull(companies.findByOwnerAndDomainIgnoreCase(owner, "127.0.0.1")
					.orElseThrow().getLocation());
			leadService.updateStatus(email, originalLead.id(), new StatusRequest("CONTACTED"));
			var rediscoveryRun = pipelineService.submit(authentication,
					new SearchRequest("Bakery", "Bakery Shop", "Pune", targetUrl));
			var rediscovered = pipelineService.status(email, rediscoveryRun.runId());
			long rediscoveryDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
			while (!isTerminal(rediscovered.status())
					&& System.nanoTime() < rediscoveryDeadline) {
				Thread.sleep(25);
				rediscovered = pipelineService.status(email, rediscoveryRun.runId());
			}
			assertEquals("FAILED", rediscovered.status());
			assertEquals(1, rediscovered.leads().size());
			assertEquals(originalLead.id(), rediscovered.leads().getFirst().id());
			assertEquals("CONTACTED", rediscovered.leads().getFirst().status());
			assertNull(originalLead.outreach());
			assertNull(rediscovered.leads().getFirst().outreach());
			assertEquals(1, leads.findByOwnerOrderByScoreDescCreatedAtDesc(owner).size());
			assertEquals(1, pipelineService.status(email, queued.runId()).leads().size());
	}

	@Test
	void privateWebsiteIsTrackedAsBlockedWithoutACompanyDescription() throws InterruptedException {
			String email = UUID.randomUUID() + "@leadscout.local";
			AppUser owner = users.save(new AppUser("Extraction Test", email, "test-hash"));
			var authentication = UsernamePasswordAuthenticationToken.authenticated(email, null, List.of());
			String targetUrl = "http://127.0.0.1/broken";
			var queued = pipelineService.submit(authentication,
					new SearchRequest("Broken site", "Healthcare", "Mumbai", targetUrl));

			long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
			var response = pipelineService.status(email, queued.runId());
			while (!isTerminal(response.status())
					&& System.nanoTime() < deadline) {
				Thread.sleep(25);
				response = pipelineService.status(email, queued.runId());
			}

			assertEquals("FAILED", response.status());
			var lead = response.leads().getFirst();
			assertEquals("INSUFFICIENT_DATA", lead.qualificationStatus());
			assertNull(lead.score());
			assertNull(lead.category());
			assertNull(lead.description());
			assertEquals("BLOCKED", lead.scrapingStatus());
			assertTrue(lead.qualificationFailureReason().contains("Website extraction failed"));
			assertNull(companies.findByOwnerAndDomainIgnoreCase(owner, "127.0.0.1")
					.orElseThrow().getIndustry());
	}

	@Test
	void companyDomainsAreNormalized() {
		assertEquals("example.com", Company.normalizeDomain(" WWW.Example.COM. "));
	}

	@Test
	void ragRepositoryRequiresBothCompanyAndOwnerScope() {
		AppUser firstOwner = users.save(new AppUser("RAG Owner One",
				UUID.randomUUID() + "@leadscout.local", "test-hash"));
		AppUser secondOwner = users.save(new AppUser("RAG Owner Two",
				UUID.randomUUID() + "@leadscout.local", "test-hash"));
		Company firstCompany = companies.save(new Company(firstOwner, "RAG Company One", "rag-one.example"));
		Company secondCompany = companies.save(new Company(secondOwner, "RAG Company Two", "rag-two.example"));
		ragChunks.save(new RagChunk(firstOwner, firstCompany, "rag-profile",
				"https://rag-one.example", "Owner one evidence", "rag-hash-one"));
		ragChunks.save(new RagChunk(secondOwner, secondCompany, "rag-profile",
				"https://rag-two.example", "Owner two evidence", "rag-hash-two"));

		assertEquals(1, ragChunks.findByCompanyAndOwner_IdAndEmbeddingProfile(
				firstCompany, firstOwner.getId(), "rag-profile").size());
		assertTrue(ragChunks.findByCompanyAndOwner_IdAndEmbeddingProfile(
				firstCompany, secondOwner.getId(), "rag-profile").isEmpty());
		assertTrue(ragChunks.findByCompanyAndOwner_IdAndEmbeddingProfile(
				secondCompany, firstOwner.getId(), "rag-profile").isEmpty());
	}

	@Test
	void ragChunkWritesAreIdempotentAndSupportLargeEmbeddingPayloads() {
		AppUser owner = users.save(new AppUser("RAG Persistence Owner",
				UUID.randomUUID() + "@leadscout.local", "test-hash"));
		Company company = companies.save(new Company(owner, "RAG Persistence", "rag-persistence.example"));
		RagChunk first = new RagChunk(owner, company, "rag-persistence-profile",
				"https://rag-persistence.example", "Company evidence", "rag-persistence-hash");
		first.setEmbeddingJson("1".repeat(40_000));
		RagChunk second = new RagChunk(owner, company, "rag-persistence-profile",
				"https://rag-persistence.example", "Company evidence", "rag-persistence-hash");
		second.setEmbeddingJson("2".repeat(40_000));
		CountDownLatch start = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(2);
		try {
			var firstWrite = executor.submit(() -> {
				start.await();
				ragChunkPersistence.replace(company, "rag-persistence-profile", List.of(first));
				return null;
			});
			var secondWrite = executor.submit(() -> {
				start.await();
				ragChunkPersistence.replace(company, "rag-persistence-profile", List.of(second));
				return null;
			});
			start.countDown();
			firstWrite.get(10, TimeUnit.SECONDS);
			secondWrite.get(10, TimeUnit.SECONDS);
		} catch (Exception exception) {
			throw new IllegalStateException("Concurrent RAG persistence test failed.", exception);
		} finally {
			executor.shutdownNow();
		}

		List<RagChunk> persisted = ragChunks.findByCompanyAndOwner_IdAndEmbeddingProfile(
				company, owner.getId(), "rag-persistence-profile");
		assertEquals(1, persisted.size());
		assertEquals(40_000, persisted.getFirst().getEmbeddingJson().length());
	}

	@Test
	void persistedPostgresEmbeddingsAreAvailableToRagRetrieval() {
		AppUser owner = users.save(new AppUser("RAG Retrieval Owner",
				UUID.randomUUID() + "@leadscout.local", "test-hash"));
		Company company = companies.save(new Company(owner, "RAG Retrieval", "rag-retrieval.example"));
		String profile = "postgres-retrieval-profile";
		String model = "test-embedding-model";
		RagChunk chunk = new RagChunk(owner, company, profile,
				"https://rag-retrieval.example", "Managed security services", "retrieval-chunk");
		chunk.setEmbeddingJson("[1.0,0.0]");
		chunk.setEmbeddingModel("openai-compatible:" + model + ":2");
		ragChunks.saveAndFlush(chunk);

		LlmProviderRegistry providers = org.mockito.Mockito.mock(LlmProviderRegistry.class);
		org.mockito.Mockito.when(providers.embeddingProfile(
				"openai-compatible", "https://provider.example/v1", model, 2)).thenReturn(profile);
		org.mockito.Mockito.when(providers.embed(
				"openai-compatible", "test-key", "https://provider.example/v1", model,
				"security services", "RETRIEVAL_QUERY", 2, 250)).thenReturn(new double[]{1.0, 0.0});
		RagService postgresRag = new RagService(ragChunks, ragChunkPersistence, providers,
				"openai-compatible", "test-key", "https://provider.example/v1",
				model, 2, 250, 120, 20, 0.5, 5);

		List<RagService.RagResult> results = postgresRag.retrieve(company, "security services", 5);

		assertEquals(1, results.size());
		assertEquals("Managed security services", results.getFirst().content());
		assertEquals(1.0, results.getFirst().score(), 0.0001);
	}

	@Test
	void repeatedRagQueueRequestsAreIdempotentAndRemainOwnerScoped() {
		AppUser owner = users.save(new AppUser("Async RAG Owner",
				UUID.randomUUID() + "@leadscout.local", "test-hash"));
		AppUser otherOwner = users.save(new AppUser("Other Async RAG Owner",
				UUID.randomUUID() + "@leadscout.local", "test-hash"));
		Company company = companies.save(new Company(owner, "Async RAG", "async-rag.example"));
		Company otherCompany = companies.save(new Company(otherOwner, "Private Async RAG", "async-rag.example"));
		List<ResearchEvidence> evidence = List.of(new ResearchEvidence("source-1",
				"Public company research evidence for asynchronous indexing.",
				"https://async-rag.example", "WEBSITE", "2026-12-27T00:00:00Z"));

		assertTrue(ragIndexingQueue.enqueue(null, company, evidence));
		assertTrue(!ragIndexingQueue.enqueue(null, company, List.of(new ResearchEvidence("source-1",
				"Public company research evidence for asynchronous indexing.",
				"https://async-rag.example", "WEBSITE", "2026-12-28T00:00:00Z"))));
		assertTrue(ragIndexingQueue.enqueue(null, otherCompany, evidence));

		assertEquals(1, ragIndexingQueue.listForOwner(owner.getEmail()).size());
		assertEquals(1, ragIndexingQueue.listForOwner(otherOwner.getEmail()).size());
		assertEquals(1, ragIndexingJobs.countByOwner_Id(owner.getId()));
		assertEquals(1, ragIndexingJobs.countByOwner_Id(otherOwner.getId()));
	}

	@Test
	void concurrentRagClaimsExecuteOnlyOneWorker() throws Exception {
		AppUser owner = users.save(new AppUser("Concurrent RAG Claim",
				UUID.randomUUID() + "@leadscout.local", "test-hash"));
		Company company = companies.save(new Company(owner, "Concurrent RAG",
				"concurrent-rag-" + UUID.randomUUID() + ".example"));
		ragIndexingQueue.enqueue(null, company, List.of());
		RagIndexingJob persisted = ragIndexingJobs
				.findByCompany_IdAndEmbeddingProfile(company.getId(), ragService.embeddingProfile(company))
				.orElseThrow();

		CountDownLatch start = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(2);
		try {
			var first = executor.submit(() -> {
				start.await();
				return ragIndexingQueue.claim(persisted.getId());
			});
			var second = executor.submit(() -> {
				start.await();
				return ragIndexingQueue.claim(persisted.getId());
			});
			start.countDown();
			RagIndexingQueueService.ClaimedJob firstResult = first.get(10, TimeUnit.SECONDS);
			RagIndexingQueueService.ClaimedJob secondResult = second.get(10, TimeUnit.SECONDS);
			assertEquals(1,
					(firstResult == null ? 0 : 1) + (secondResult == null ? 0 : 1));
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	void concurrentRagCompletionAndFailureKeepsTerminalOutcome() throws Exception {
		AppUser owner = users.save(new AppUser("Concurrent RAG Completion",
				UUID.randomUUID() + "@leadscout.local", "test-hash"));
		Company company = companies.save(new Company(owner, "Concurrent RAG Completion",
				"concurrent-rag-completion-" + UUID.randomUUID() + ".example"));
		ragIndexingQueue.enqueue(null, company, List.of());
		RagIndexingJob persisted = ragIndexingJobs
				.findByCompany_IdAndEmbeddingProfile(company.getId(), ragService.embeddingProfile(company))
				.orElseThrow();
		assertTrue(ragIndexingQueue.claim(persisted.getId()) != null);

		CountDownLatch start = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(2);
		try {
			var completion = executor.submit(() -> {
				start.await();
				ragIndexingQueue.complete(persisted.getId());
				return null;
			});
			var failure = executor.submit(() -> {
				start.await();
				ragIndexingQueue.fail(persisted.getId(),
						new IllegalStateException("Concurrent provider failure"));
				return null;
			});
			start.countDown();
			completion.get(10, TimeUnit.SECONDS);
			failure.get(10, TimeUnit.SECONDS);
		} finally {
			executor.shutdownNow();
		}

		RagIndexingJob terminal = ragIndexingJobs.findById(persisted.getId()).orElseThrow();
		assertTrue(List.of("COMPLETED", "FAILED").contains(terminal.getStatus()));
		if ("COMPLETED".equals(terminal.getStatus())) {
			assertNull(terminal.getLastError());
		} else {
			assertTrue(terminal.getLastError() != null);
		}
	}

	@Test
	void concurrentCompanyDiscoveryReusesOneCompanyAndLead() throws InterruptedException {
		String email = UUID.randomUUID() + "@leadscout.local";
		AppUser owner = users.save(new AppUser("Concurrent Pipeline", email, "test-hash"));
		var authentication = UsernamePasswordAuthenticationToken.authenticated(email, null, List.of());
		String targetUrl = "http://127.0.0.1/concurrent";
		var first = pipelineService.submit(authentication,
				new SearchRequest("Bakery", "Bakery Shop", "Pune", targetUrl));
		var second = pipelineService.submit(authentication,
				new SearchRequest("Bakery", "Bakery Shop", "Pune", targetUrl));

		var firstStatus = awaitPipeline(email, first.runId());
		var secondStatus = awaitPipeline(email, second.runId());

		assertEquals(1, companies.findByOwnerAndDomainIgnoreCase(owner, "127.0.0.1").stream().count());
		assertEquals(1, leads.findByOwnerOrderByScoreDescCreatedAtDesc(owner).size());
		assertEquals(1, firstStatus.leads().size());
		assertEquals(1, secondStatus.leads().size());
	}

	private com.major.lead_scout.dto.ApiDtos.PipelineRunResponse awaitPipeline(String email, Long runId)
			throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		var response = pipelineService.status(email, runId);
		while (!isTerminal(response.status()) && System.nanoTime() < deadline) {
			Thread.sleep(25);
			response = pipelineService.status(email, runId);
		}
		return response;
	}

	@Test
	void leadAndDashboardServicesReturnLazyRelationshipDataAsDtos() {
		String email = UUID.randomUUID() + "@leadscout.local";
		AppUser owner = users.save(new AppUser("DTO Test", email, "test-hash"));
		Company company = new Company(owner, "DTO Company", "dto.example");
		company.setIndustry("Technology");
		companies.save(company);
		LeadRecord lead = new LeadRecord(owner, company, 82, "HOT");
		lead.setEvidence("Publicly verified");
		leads.save(lead);

		var detail = leadService.detail(email, lead.getId());
		assertEquals("DTO Company", detail.companyName());
		assertNull(detail.industry());
		assertEquals("PENDING", detail.qualificationStatus());
		assertEquals(82, detail.legacyScore());

		var dashboard = dashboardService.get(email);
		assertEquals(1, dashboard.get("totalCompanies"));
		var recentLeads = (List<?>) dashboard.get("recentLeads");
		assertEquals(1, recentLeads.size());
		assertTrue(recentLeads.getFirst().toString().contains("DTO Company"));
	}

	@Test
	void pagedLeadSearchFiltersAndCountsWithinTheCurrentOwner() {
		String email = UUID.randomUUID() + "@leadscout.local";
		AppUser owner = users.save(new AppUser("Paged Test", email, "test-hash"));
		Company firstCompany = companies.save(new Company(owner, "Paged One", "paged-one.example"));
		Company secondCompany = companies.save(new Company(owner, "Paged Two", "paged-two.example"));
		leads.save(new LeadRecord(owner, firstCompany, 82, "HOT"));
		leads.save(new LeadRecord(owner, secondCompany, 74, "WARM"));

		var firstPage = leadService.listPage(email, 0, 1, "", "ALL");
		assertEquals(1, firstPage.content().size());
		assertEquals(2, firstPage.totalElements());
		assertEquals(2, firstPage.totalPages());

		var filtered = leadService.listPage(email, 0, 10, "paged one", "UNCLASSIFIED");
		assertEquals(1, filtered.totalElements());
		assertEquals("Paged One", filtered.content().getFirst().companyName());
	}

	@Test
	void outreachHistoryReturnsVersionedAiDraftsForTheLeadOwner() {
		String email = UUID.randomUUID() + "@leadscout.local";
		AppUser owner = users.save(new AppUser("Outreach History Test", email, "test-hash"));
		Company company = companies.save(new Company(owner, "History Company", "history.example"));
		LeadRecord lead = leads.save(new LeadRecord(owner, company, 82, "HOT"));
		aiAgentResults.save(new AiAgentResult(owner, lead, "OUTREACH", 1, "v1", "test-model",
				"""
				{"output":{"subject":{"value":"First subject"},"body":{"value":"First body"}}}
				"""));
		aiAgentResults.save(new AiAgentResult(owner, lead, "OUTREACH", 2, "v1", "test-model",
				"""
				{"output":{"subject":{"value":"Second subject"},"body":{"value":"Second body"}}}
				"""));

		var history = leadService.outreachVersions(email, lead.getId());

		assertEquals(2, history.size());
		assertEquals(2, history.getFirst().version());
		assertEquals("Second subject", history.getFirst().subject());
		assertEquals("First body", history.getLast().body());
		assertThrows(IllegalArgumentException.class,
				() -> leadService.outreachVersions("different-owner@leadscout.local", lead.getId()));
	}

	private boolean isTerminal(String status) {
		return "COMPLETED".equals(status) || "PARTIALLY_COMPLETED".equals(status)
				|| "FAILED".equals(status);
	}

}
