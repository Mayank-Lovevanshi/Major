import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import api from '../api';
import type { Lead } from './Leads';

export default function LeadDetail() {
  const { id } = useParams();
  const [lead, setLead] = useState<Lead | null>(null);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState('');
  useEffect(() => { api.get(`/leads/${id}`).then(({ data }) => setLead(data)).catch((err) => setError(err?.response?.data?.error || 'Unable to load lead')); }, [id]);
  const updateStatus = async (status: string) => {
    try { const { data } = await api.patch(`/leads/${id}/status`, { status }); setLead(data); setSaved('Status updated'); }
    catch (err: any) { setError(err?.response?.data?.error || 'Unable to update status'); }
  };
  const saveOutreach = async () => {
    if (!lead?.outreach) return;
    try { const { data } = await api.patch(`/leads/${id}/outreach`, lead.outreach); setLead({...lead, outreach: data}); setSaved('Outreach draft saved'); }
    catch (err: any) { setError(err?.response?.data?.error || 'Unable to save draft'); }
  };
  const runAgent = async (agent: 'analysis' | 'strategy' | 'outreach/generate') => {
    if (!lead) return;
    setSaved('');
    setError('');
    try {
      if (agent === 'outreach/generate') {
        const { data } = await api.post(`/leads/${id}/outreach/generate`);
        setLead({...lead, outreach: data});
      } else {
        await api.post(`/leads/${id}/${agent}`);
      }
      setSaved(agent === 'analysis' ? 'Company analysis completed' : agent === 'strategy' ? 'Strategy completed' : 'Outreach draft generated');
    } catch (err: any) {
      setError(err?.response?.data?.error || 'Agent execution failed');
    }
  };
  if (error) return <div className="error-state">{error}</div>;
  if (!lead) return <div className="loading-state">Loading lead...</div>;
  return (
    <>
      <div className="breadcrumb"><Link to="/leads">Leads</Link><span>/</span><span>{lead.companyName}</span></div>
      <div className="page-heading"><div><p className="eyebrow">{lead.domain}</p><h1>{lead.companyName}</h1></div><select value={lead.status} onChange={(e) => updateStatus(e.target.value)}><option>NEW</option><option>CONTACTED</option><option>QUALIFIED</option><option>REJECTED</option></select></div>
      {saved && <div className="success-state">{saved}</div>}
      <div className="detail-grid">
        <section className="panel detail-main">
          <div className="panel-heading"><div><p className="eyebrow">AI analysis</p><h2>Company profile</h2></div><span className={`badge ${lead.category.toLowerCase()}`}>{lead.category}</span></div>
          <div className="button-row" style={{ padding: '12px 0 0' }}>
            <button className="button secondary" type="button" onClick={() => runAgent('analysis')}>Run analysis</button>
            <button className="button secondary" type="button" onClick={() => runAgent('strategy')}>Run strategy</button>
          </div>
          <p className="detail-description">{lead.description || 'No public description was extracted.'}</p>
          <div className="detail-facts"><div><span>Industry</span><strong>{lead.industry || 'Unknown'}</strong></div><div><span>Location</span><strong>{lead.location || 'Unknown'}</strong></div><div><span>Score</span><strong>{lead.score}/100</strong></div></div>
          <h3>Insights</h3><p>{lead.insights}</p>
          <h3>Verified evidence</h3><p>{lead.evidence}</p>{lead.sourceUrl && <a className="source-link" href={lead.sourceUrl} target="_blank" rel="noreferrer">{lead.sourceUrl}</a>}
        </section>
        <aside className="panel outreach-panel">
          <div className="panel-heading"><div><p className="eyebrow">Human review required</p><h2>Outreach draft</h2></div></div>
          {lead.outreach ? <>
            <label>Subject<input value={lead.outreach.subject} onChange={(e) => setLead({...lead, outreach: {...lead.outreach!, subject: e.target.value}})} /></label>
            <label>Email body<textarea rows={13} value={lead.outreach.body} onChange={(e) => setLead({...lead, outreach: {...lead.outreach!, body: e.target.value}})} /></label>
            <div className="button-row"><button className="button secondary" type="button" onClick={saveOutreach}>Save draft</button><button className="button primary" type="button" onClick={() => { if (lead.outreach) api.patch(`/leads/${id}/outreach`, {...lead.outreach, status: 'APPROVED'}).then(({ data }) => setLead({...lead, outreach: data})) }}>Approve</button></div>
            <div className="button-row"><button className="button secondary" type="button" onClick={() => runAgent('outreach/generate')}>Generate with AI</button><button className="button secondary" type="button" onClick={() => { if (lead.outreach) api.patch(`/leads/${id}/outreach`, {...lead.outreach, status: 'REJECTED'}).then(({ data }) => setLead({...lead, outreach: data})) }}>Reject</button></div>
          </> : <div className="empty-state">No outreach draft generated.</div>}
        </aside>
      </div>
    </>
  );
}
