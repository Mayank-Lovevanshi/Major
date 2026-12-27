import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import api from '../api';

export default function Pipeline() {
  const navigate = useNavigate();
  const [form, setForm] = useState({ query: '', industry: '', location: '', targetUrl: '' });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [progress, setProgress] = useState('');
  const submit = async (event: FormEvent) => {
    event.preventDefault(); setLoading(true); setError(''); setProgress('Queueing pipeline...');
    try {
      const { data: run } = await api.post<{ runId: number }>('/pipeline/runs', form);
      while (true) {
        const { data: status } = await api.get<{
          status: string;
          stage: string;
          discoveredCount: number;
          processedCount: number;
          errorMessage: string | null;
        }>(`/pipeline/runs/${run.runId}`);
        if (status.status === 'COMPLETED') {
          navigate('/leads');
          return;
        }
        if (status.status === 'FAILED') {
          setError(status.errorMessage || 'Pipeline execution failed');
          setProgress('');
          return;
        }
        const stage = status.stage.toLowerCase().replaceAll('_', ' ');
        setProgress(status.discoveredCount > 0
          ? `${stage}: ${status.processedCount} of ${status.discoveredCount} companies`
          : `Pipeline ${stage}...`);
        await new Promise((resolve) => window.setTimeout(resolve, 1000));
      }
    } catch (err: any) { setError(err?.response?.data?.error || 'Pipeline execution failed'); }
    finally { setLoading(false); }
  };
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">CRM & Pipeline</p><h1>Run lead discovery</h1></div></div>
      <div className="pipeline-layout">
        <section className="panel">
          <div className="panel-heading"><div><p className="eyebrow">Discovery criteria</p><h2>Search parameters</h2></div></div>
          <form className="form-stack pipeline-form" onSubmit={submit}>
            {error && <div className="error-state">{error}</div>}
            {progress && <div role="status" aria-live="polite">{progress}</div>}
            <label>Search query<textarea value={form.query} onChange={(e) => setForm({...form, query: e.target.value})} placeholder="Cold chain logistics companies in the Midwest" required /></label>
            <div className="form-grid"><label>Industry<input value={form.industry} onChange={(e) => setForm({...form, industry: e.target.value})} placeholder="Logistics" /></label><label>Location<input value={form.location} onChange={(e) => setForm({...form, location: e.target.value})} placeholder="United States" /></label></div>
            <label>Target company URL (optional)<input type="url" value={form.targetUrl} onChange={(e) => setForm({...form, targetUrl: e.target.value})} placeholder="https://example.com" /></label>
            <button className="button primary" type="submit" disabled={loading}><span className="material-symbols-outlined">{loading ? 'progress_activity' : 'rocket_launch'}</span>{loading ? 'Running pipeline...' : 'Run pipeline'}</button>
          </form>
        </section>
        <aside className="panel process-panel"><p className="eyebrow">Agent workflow</p><h2>Execution plan</h2>{['Discovery','Website research','Evidence extraction','Lead scoring','Outreach draft'].map((step, index) => <div className="process-step" key={step}><span>{index + 1}</span><div><strong>{step}</strong><p>{index === 0 ? 'Search configured sources' : index === 4 ? 'Human approval required' : 'Store grounded evidence'}</p></div></div>)}</aside>
      </div>
    </>
  );
}
