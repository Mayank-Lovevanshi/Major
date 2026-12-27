import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../api';
import { apiErrorMessage } from '../utils/apiErrors';

type PipelineRun = {
  runId: number;
  status: string;
  stage: string;
  discoveredCount: number;
  processedCount: number;
  successfulCount: number;
  failedCount: number;
  errorMessage: string | null;
  createdAt: string;
  metrics?: {
    executionDurationMs: number | null;
    rejectedCount: number;
    newCompanyCount: number;
    reusedCompanyCount: number;
    researchSuccessfulCount: number;
    researchFailedCount: number;
    researchDisallowedCount: number;
    evidenceCollectedCount: number;
    qualificationSuccessfulCount: number;
    qualificationFailedCount: number;
    qualificationSkippedCount: number;
    qualificationInsufficientCount: number;
    ragSuccessfulCount: number;
    ragFailedCount: number;
    ragSkippedCount: number;
    ragQueuedCount: number;
    ragRunningCount: number;
    ragIndexingStatus: string;
  };
};

type ExecutionLog = {
  id: number;
  runId: number;
  companyId: number | null;
  stage: string;
  level: 'DEBUG' | 'INFO' | 'WARN' | 'ERROR';
  message: string;
  durationMs: number | null;
  createdAt: string;
};

type RagIndexingJob = {
  jobId: number;
  pipelineRunId: number | null;
  companyId: number;
  domain: string;
  status: string;
  attempts: number;
  lastError: string | null;
  createdAt: string;
  updatedAt: string;
};

const activeStatuses = new Set(['QUEUED', 'RUNNING']);

function formatTime(value: string) {
  return new Intl.DateTimeFormat(undefined, {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).format(new Date(value));
}

export default function Monitoring() {
  const [runs, setRuns] = useState<PipelineRun[]>([]);
  const [selectedRunId, setSelectedRunId] = useState<number | null>(null);
  const [logs, setLogs] = useState<ExecutionLog[]>([]);
  const [ragJobs, setRagJobs] = useState<RagIndexingJob[]>([]);
  const [level, setLevel] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const selectedRun = runs.find((run) => run.runId === selectedRunId);
  const hasActiveRuns = runs.some((run) => activeStatuses.has(run.status));
  const selectedRunIsActive = selectedRun != null && activeStatuses.has(selectedRun.status);

  useEffect(() => {
    const controller = new AbortController();
    const loadRuns = async () => {
      try {
        const { data } = await api.get<PipelineRun[]>('/pipeline/runs', { signal: controller.signal });
        if (controller.signal.aborted) return;
        setRuns(data);
        setSelectedRunId((current) => current ?? data[0]?.runId ?? null);
        setError('');
      } catch (requestError) {
        if (!controller.signal.aborted) setError(apiErrorMessage(requestError, 'Unable to load pipeline runs.'));
      } finally {
        if (!controller.signal.aborted) setLoading(false);
      }
    };
    void loadRuns();
    return () => controller.abort();
  }, []);

  useEffect(() => {
    if (!hasActiveRuns) return undefined;
    const controller = new AbortController();
    let timeout: number | undefined;
    let shouldPoll = true;
    const pollRuns = async () => {
      try {
        const { data } = await api.get<PipelineRun[]>('/pipeline/runs', { signal: controller.signal });
        if (controller.signal.aborted) return;
        setRuns(data);
        setError('');
        shouldPoll = data.some((run) => activeStatuses.has(run.status));
      } catch (requestError) {
        if (!controller.signal.aborted) setError(apiErrorMessage(requestError, 'Unable to refresh pipeline runs.'));
      }
      if (!controller.signal.aborted && shouldPoll) timeout = window.setTimeout(pollRuns, 3000);
    };
    timeout = window.setTimeout(pollRuns, 3000);
    return () => {
      controller.abort();
      if (timeout !== undefined) window.clearTimeout(timeout);
    };
  }, [hasActiveRuns]);

  useEffect(() => {
    const controller = new AbortController();
    let timeout: number | undefined;
    let shouldPoll = false;
    let loadedJobs = false;
    const loadRagJobs = async () => {
      try {
        const { data } = await api.get<RagIndexingJob[]>('/pipeline/rag-indexing', { signal: controller.signal });
        if (controller.signal.aborted) return;
        setRagJobs(data);
        loadedJobs = true;
        shouldPoll = data.some((job) => ['PENDING', 'RUNNING'].includes(job.status));
      } catch (requestError) {
        if (!controller.signal.aborted) setError(apiErrorMessage(requestError, 'Unable to load RAG indexing status.'));
      }
      if (!controller.signal.aborted && loadedJobs && shouldPoll) timeout = window.setTimeout(loadRagJobs, 3000);
    };
    void loadRagJobs();
    return () => {
      controller.abort();
      if (timeout !== undefined) window.clearTimeout(timeout);
    };
  }, []);

  useEffect(() => {
    if (selectedRunId == null) {
      return undefined;
    }
    const controller = new AbortController();
    let timeout: number | undefined;
    const loadLogs = async () => {
      try {
        const { data } = await api.get<ExecutionLog[]>(`/pipeline/runs/${selectedRunId}/logs`, {
          params: { level: level || undefined, limit: 100 },
          signal: controller.signal,
        });
        if (controller.signal.aborted) return;
        setLogs(data);
        setError('');
      } catch (requestError) {
        if (!controller.signal.aborted) setError(apiErrorMessage(requestError, 'Unable to load execution logs.'));
      }
      if (!controller.signal.aborted && selectedRunIsActive) timeout = window.setTimeout(loadLogs, 3000);
    };
    void loadLogs();
    return () => {
      controller.abort();
      if (timeout !== undefined) window.clearTimeout(timeout);
    };
  }, [level, selectedRunId, selectedRunIsActive]);

  const metric = (label: string, value: number, icon: string) => (
    <div className="metric-card" key={label}>
      <span className="metric-icon material-symbols-outlined">{icon}</span>
      <div><span>{label}</span><strong>{value}</strong></div>
    </div>
  );

  return (
    <>
      <div className="page-heading">
        <div><p className="eyebrow">System</p><h1>Pipeline monitoring</h1></div>
        <Link className="button primary" to="/pipeline">
          <span className="material-symbols-outlined">rocket_launch</span>Run pipeline
        </Link>
      </div>
      {error && <div className="error-state" role="alert">{error}</div>}
      {loading ? <div className="loading-state" role="status">Loading execution history...</div> : runs.length === 0 ? (
        <section className="panel empty-state">
          <span className="material-symbols-outlined">monitoring</span>
          <h2>No execution history</h2>
          <p>Run a pipeline to begin monitoring.</p>
        </section>
      ) : (
        <>
          <div className="metric-grid monitoring-metrics">
            {metric('Discovered', selectedRun?.discoveredCount ?? 0, 'travel_explore')}
            {metric('Successful', selectedRun?.successfulCount ?? 0, 'check_circle')}
            {metric('Failed', selectedRun?.failedCount ?? 0, 'error')}
            {metric('Recent runs', runs.length, 'monitoring')}
          </div>
          <div className="monitoring-layout">
            <section className="panel">
              <div className="panel-heading">
                <div><p className="eyebrow">Execution history</p><h2>Recent runs</h2></div>
              </div>
              <div className="monitor-run-list">
                {runs.map((run) => (
                  <button
                    className={`monitor-run${run.runId === selectedRunId ? ' selected' : ''}`}
                    key={run.runId}
                    onClick={() => setSelectedRunId(run.runId)}
                    type="button"
                  >
                    <span className="monitor-run-heading">
                      <strong>Pipeline #{run.runId}</strong>
                      <span className={`badge run-status ${run.status.toLowerCase()}`}>{run.status}</span>
                    </span>
                    <span className="monitor-run-meta">{run.stage.replaceAll('_', ' ')} · {run.discoveredCount} discovered</span>
                    <time dateTime={run.createdAt}>{formatTime(run.createdAt)}</time>
                  </button>
                ))}
              </div>
            </section>
            <section className="panel">
              <div className="panel-heading monitoring-log-heading">
                <div>
                  <p className="eyebrow">Pipeline execution #{selectedRun?.runId}</p>
                  <h2>{selectedRun?.status ?? 'Execution logs'}</h2>
                </div>
                <label className="monitor-log-filter">
                  <span className="visually-hidden">Filter logs by level</span>
                  <select aria-label="Filter logs by level" value={level} onChange={(event) => setLevel(event.target.value)}>
                    <option value="">All levels</option>
                    <option value="INFO">INFO</option>
                    <option value="DEBUG">DEBUG</option>
                    <option value="WARN">WARN</option>
                    <option value="ERROR">ERROR</option>
                  </select>
                </label>
              </div>
              {selectedRun?.errorMessage && <div className="monitor-run-error">{selectedRun.errorMessage}</div>}
              {selectedRun?.metrics && (
                <p className="monitor-run-meta" aria-label="Pipeline outcome metrics">
                  Duration: {selectedRun.metrics.executionDurationMs ?? 0} ms · Rejected: {selectedRun.metrics.rejectedCount}
                  · New/reused: {selectedRun.metrics.newCompanyCount}/{selectedRun.metrics.reusedCompanyCount}
                  · Research success/failed/disallowed: {selectedRun.metrics.researchSuccessfulCount}/
                  {selectedRun.metrics.researchFailedCount}/{selectedRun.metrics.researchDisallowedCount}
                  · Evidence: {selectedRun.metrics.evidenceCollectedCount}
                  · Qualification success/failed/skipped/insufficient: {selectedRun.metrics.qualificationSuccessfulCount}/
                  {selectedRun.metrics.qualificationFailedCount}/{selectedRun.metrics.qualificationSkippedCount}/
                  {selectedRun.metrics.qualificationInsufficientCount}
                  · RAG status: {selectedRun.metrics.ragIndexingStatus}
                  · RAG queued/running/success/failed/skipped: {selectedRun.metrics.ragQueuedCount}/
                  {selectedRun.metrics.ragRunningCount}/{selectedRun.metrics.ragSuccessfulCount}/
                  {selectedRun.metrics.ragFailedCount}/{selectedRun.metrics.ragSkippedCount}
                </p>
              )}
              {logs.length ? (
                <ol className="execution-log-list">
                  {logs.map((log) => (
                    <li className={`execution-log ${log.level.toLowerCase()}`} key={log.id}>
                      <time dateTime={log.createdAt}>{formatTime(log.createdAt)}</time>
                      <span className={`badge log-level ${log.level.toLowerCase()}`}>{log.level}</span>
                      <div className="execution-log-detail">
                        <strong>{log.stage.replaceAll('_', ' ')}</strong>
                        <p>{log.message}</p>
                        {log.companyId != null && <small>Company #{log.companyId}</small>}
                      </div>
                      {log.durationMs != null && <span className="execution-log-duration">{log.durationMs} ms</span>}
                    </li>
                  ))}
                </ol>
              ) : (
                <div className="empty-state monitoring-empty">
                  <span className="material-symbols-outlined">receipt_long</span>
                  <h2>No logs for this run</h2>
                  <p>Execution events will appear here as the pipeline progresses.</p>
                </div>
              )}
              <div className="monitoring-rag-jobs">
                <h3>Asynchronous RAG indexing</h3>
                {ragJobs.length ? (
                  <ol className="execution-log-list">
                    {ragJobs.map((job) => (
                      <li className="execution-log" key={job.jobId}>
                        <span className={`badge run-status ${job.status.toLowerCase()}`}>{job.status}</span>
                        <div className="execution-log-detail">
                          <strong>{job.domain}</strong>
                          <p>Company #{job.companyId} · Attempt {job.attempts}{job.pipelineRunId == null ? '' : ` · Pipeline #${job.pipelineRunId}`}</p>
                          {job.lastError && <small>{job.lastError}</small>}
                        </div>
                      </li>
                    ))}
                  </ol>
                ) : <p>No RAG indexing jobs.</p>}
              </div>
            </section>
          </div>
        </>
      )}
    </>
  );
}
