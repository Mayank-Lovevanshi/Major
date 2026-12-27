import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import api from '../api';
import { apiErrorMessage } from '../utils/apiErrors';

const workflowSteps = [
  { id: 'DISCOVERY', label: 'Discovery', detail: 'Find companies matching your query' },
  { id: 'RESEARCH', label: 'Website research', detail: 'Collect public company evidence' },
  { id: 'SCORING', label: 'Qualification', detail: 'Score leads against your criteria' },
  { id: 'RAG_INDEXING', label: 'Indexing', detail: 'Prepare research for AI workflows' },
];

type PipelineRunStatus = {
  status: string;
  stage: string;
  discoveredCount: number;
  processedCount: number;
  errorMessage: string | null;
  metrics: {
    ragSuccessfulCount: number;
    ragFailedCount: number;
    ragSkippedCount: number;
    ragQueuedCount: number;
    ragRunningCount: number;
    ragIndexingStatus: string;
  } | null;
};

const activePipelineStatuses = new Set(['QUEUED', 'RUNNING']);

function waitForNextPoll(delay: number, signal: AbortSignal) {
  return new Promise<boolean>((resolve) => {
    if (signal.aborted) {
      resolve(false);
      return;
    }

    const timeout = window.setTimeout(() => {
      signal.removeEventListener('abort', cancel);
      resolve(true);
    }, delay);
    const cancel = () => {
      window.clearTimeout(timeout);
      resolve(false);
    };
    signal.addEventListener('abort', cancel, { once: true });
  });
}

export default function Pipeline() {
  const navigate = useNavigate();
  const pollController = useRef<AbortController | null>(null);
  const [form, setForm] = useState({
    query: '',
    industry: '',
    location: '',
    targetUrl: '',
    productOrServiceDescription: '',
    targetIndustries: '',
    targetLocations: '',
    idealCompanySize: '',
    idealCustomerProfile: '',
    targetBusinessProblems: '',
    mandatoryCriteria: '',
    optionalCriteria: '',
  });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [runStatus, setRunStatus] = useState<PipelineRunStatus | null>(null);
  useEffect(() => () => pollController.current?.abort(), []);
  const splitList = (value: string) => value.split(/[\n,]/).map((item) => item.trim()).filter(Boolean);
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (pollController.current) return;
    const controller = new AbortController();
    pollController.current = controller;
    setLoading(true); setError(''); setRunStatus(null);
    try {
      const { data: run } = await api.post<{ runId: number }>('/pipeline/runs', {
        query: form.query,
        industry: form.industry,
        location: form.location,
        targetUrl: form.targetUrl,
        qualificationContext: {
          productOrServiceDescription: form.productOrServiceDescription,
          targetIndustries: splitList(form.targetIndustries),
          targetLocations: splitList(form.targetLocations),
          idealCompanySize: form.idealCompanySize,
          idealCustomerProfile: form.idealCustomerProfile,
          targetBusinessProblems: splitList(form.targetBusinessProblems),
          mandatoryCriteria: splitList(form.mandatoryCriteria),
          optionalCriteria: splitList(form.optionalCriteria),
        },
      }, { signal: controller.signal });
      while (!controller.signal.aborted) {
        const { data: status } = await api.get<{
          status: string; stage: string; discoveredCount: number; processedCount: number;
          errorMessage: string | null; metrics: PipelineRunStatus['metrics'];
        }>(`/pipeline/runs/${run.runId}`, { signal: controller.signal });
        if (controller.signal.aborted) return;
        setRunStatus(status);
        if (!activePipelineStatuses.has(status.status)) {
          if (status.status === 'COMPLETED') navigate('/leads');
          else setError(status.errorMessage || 'Pipeline execution failed');
          return;
        }
        if (!await waitForNextPoll(1000, controller.signal)) return;
      }
    } catch (err: unknown) {
      if (!controller.signal.aborted) setError(apiErrorMessage(err, 'Pipeline execution failed'));
    } finally {
      if (pollController.current === controller) pollController.current = null;
      if (!controller.signal.aborted) setLoading(false);
    }
  };
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">CRM & Pipeline</p><h1>Run lead discovery</h1></div></div>
      <div className="pipeline-layout">
        <section className="panel">
          <div className="panel-heading"><div><p className="eyebrow">Discovery criteria</p><h2>Search parameters</h2></div></div>
          <form className="form-stack pipeline-form" onSubmit={submit}>
            {error && <div className="error-state" role="alert">{error}</div>}
            {loading && <div className="pipeline-progress" role="status" aria-live="polite">
              <strong>{runStatus ? `Pipeline ${runStatus.stage.toLowerCase().replaceAll('_', ' ')}` : 'Queueing pipeline...'}</strong>
              {runStatus && runStatus.discoveredCount > 0 && <span>{runStatus.processedCount} of {runStatus.discoveredCount} companies processed</span>}
            </div>}
            <label>Search query<textarea value={form.query} onChange={(e) => setForm({...form, query: e.target.value})} placeholder="Cold chain logistics companies in the Midwest" required /></label>
            <div className="form-grid"><label>Discovery industry filter<input value={form.industry} onChange={(e) => setForm({...form, industry: e.target.value})} placeholder="Logistics" /></label><label>Discovery location filter<input value={form.location} onChange={(e) => setForm({...form, location: e.target.value})} placeholder="United States" /></label></div>
            <label>Target company URL (optional)<input type="url" value={form.targetUrl} onChange={(e) => setForm({...form, targetUrl: e.target.value})} placeholder="https://example.com" /></label>
            <div className="qualification-context-form">
              <div><p className="eyebrow">Qualification context</p><h3>What are you selling?</h3><p>Search filters help discover companies. Qualification uses only this offering context and researched evidence.</p></div>
              <label>Product or service description<textarea value={form.productOrServiceDescription} onChange={(e) => setForm({...form, productOrServiceDescription: e.target.value})} placeholder="Describe the offering, the value it provides, and the types of organizations it serves." required maxLength={2000} /></label>
              <div className="form-grid">
                <label>Target industries<input value={form.targetIndustries} onChange={(e) => setForm({...form, targetIndustries: e.target.value})} placeholder="Healthcare, logistics" /></label>
                <label>Target locations<input value={form.targetLocations} onChange={(e) => setForm({...form, targetLocations: e.target.value})} placeholder="India, United States" /></label>
              </div>
              <label>Ideal company size<input value={form.idealCompanySize} onChange={(e) => setForm({...form, idealCompanySize: e.target.value})} placeholder="For example: 100-1,000 employees" maxLength={300} /></label>
              <label>Ideal customer profile<textarea value={form.idealCustomerProfile} onChange={(e) => setForm({...form, idealCustomerProfile: e.target.value})} placeholder="Business model, target market, maturity, and relevant operating traits" maxLength={2000} /></label>
              <label>Business problems this offering solves<textarea value={form.targetBusinessProblems} onChange={(e) => setForm({...form, targetBusinessProblems: e.target.value})} placeholder="Separate multiple items with commas or new lines" /></label>
              <label>Mandatory qualification criteria<textarea value={form.mandatoryCriteria} onChange={(e) => setForm({...form, mandatoryCriteria: e.target.value})} placeholder="Criteria that must be verified; separate with commas or new lines" /></label>
              <label>Optional qualification criteria<textarea value={form.optionalCriteria} onChange={(e) => setForm({...form, optionalCriteria: e.target.value})} placeholder="Helpful but non-essential criteria; separate with commas or new lines" /></label>
            </div>
            <button className="button primary" type="submit" disabled={loading}><span className="material-symbols-outlined">{loading ? 'progress_activity' : 'rocket_launch'}</span>{loading ? 'Running pipeline...' : 'Run pipeline'}</button>
          </form>
        </section>
        <aside className="panel process-panel" aria-label="Pipeline progress">
          <p className="eyebrow">Pipeline workflow</p><h2>Execution progress</h2>
          {workflowSteps.map((step, index) => {
            const activeIndex = workflowSteps.findIndex(({ id }) => id === runStatus?.stage);
            const complete = runStatus?.stage === 'COMPLETED' || (activeIndex >= 0 && index < activeIndex);
            const active = loading && runStatus?.stage === step.id;
            return <div className={`process-step${complete ? ' complete' : ''}${active ? ' active' : ''}`} key={step.id} aria-current={active ? 'step' : undefined}>
              <span>{complete ? '✓' : index + 1}</span>
              <div><strong>{step.label}</strong><p>{step.detail}</p></div>
            </div>;
          })}
          {runStatus && runStatus.discoveredCount > 0 && <p className="pipeline-count" aria-live="polite">{runStatus.processedCount} / {runStatus.discoveredCount} companies processed</p>}
          {runStatus?.metrics && (
            <p className="pipeline-count" aria-live="polite">
              RAG: {runStatus.metrics.ragIndexingStatus} · queued {runStatus.metrics.ragQueuedCount}
              · running {runStatus.metrics.ragRunningCount}
              · successful {runStatus.metrics.ragSuccessfulCount}
              · failed {runStatus.metrics.ragFailedCount}
            </p>
          )}
          {error && runStatus?.stage && <p className="pipeline-failed">Stopped during {runStatus.stage.toLowerCase().replaceAll('_', ' ')}</p>}
        </aside>
      </div>
    </>
  );
}
