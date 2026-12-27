import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import api from '../api';
import type { Lead, QualificationContext } from './Leads';

const emptyContext: QualificationContext = {
  productOrServiceDescription: '',
  targetIndustries: [],
  targetLocations: [],
  idealCompanySize: '',
  idealCustomerProfile: '',
  targetBusinessProblems: [],
  mandatoryCriteria: [],
  optionalCriteria: [],
};

const dimensionNames: Record<string, string> = {
  business_product_fit: 'Business and product fit',
  industry_relevance: 'Industry relevance',
  business_need_buying_signals: 'Business need and buying signals',
  company_profile_fit: 'Company profile fit',
  geographic_relevance: 'Geographic relevance',
  evidence_quality: 'Evidence quality',
};

const splitList = (value: string) => value.split(/[\n,]/).map((item) => item.trim()).filter(Boolean);

export default function LeadDetail() {
  const { id } = useParams();
  const [lead, setLead] = useState<Lead | null>(null);
  const [context, setContext] = useState<QualificationContext>(emptyContext);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState('');
  const [requalifying, setRequalifying] = useState(false);

  useEffect(() => {
    api.get(`/leads/${id}`).then(({ data }) => {
      setLead(data);
      setContext(data.qualificationContext || emptyContext);
    }).catch((err) => setError(err?.response?.data?.error || 'Unable to load lead'));
  }, [id]);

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

  const requalify = async () => {
    if (!lead) return;
    setRequalifying(true);
    setSaved('');
    setError('');
    try {
      const { data } = await api.post(`/leads/${id}/qualification`, context);
      setLead(data);
      setContext(data.qualificationContext || context);
      setSaved(data.qualificationStatus === 'QUALIFIED'
        ? 'Lead requalified'
        : `Qualification status: ${data.qualificationStatus.replaceAll('_', ' ')}`);
    } catch (err: any) {
      setError(err?.response?.data?.error || 'Unable to requalify lead');
    } finally {
      setRequalifying(false);
    }
  };

  const setListContext = (field: 'targetIndustries' | 'targetLocations' | 'targetBusinessProblems' | 'mandatoryCriteria' | 'optionalCriteria', value: string) => {
    setContext({ ...context, [field]: splitList(value) });
  };

  if (error && !lead) return <div className="error-state">{error}</div>;
  if (!lead) return <div className="loading-state">Loading lead...</div>;
  const isQualified = lead.qualificationStatus === 'QUALIFIED' && lead.score != null && lead.category != null;
  const badgeText = isQualified ? lead.category! : lead.qualificationStatus.replaceAll('_', ' ');

  return (
    <>
      <div className="breadcrumb"><Link to="/leads">Leads</Link><span>/</span><span>{lead.companyName}</span></div>
      <div className="page-heading"><div><p className="eyebrow">{lead.domain}</p><h1>{lead.companyName}</h1></div><select value={lead.status} onChange={(e) => updateStatus(e.target.value)}><option>NEW</option><option>CONTACTED</option><option>QUALIFIED</option><option>REJECTED</option></select></div>
      {error && <div className="error-state">{error}</div>}
      {saved && <div className="success-state">{saved}</div>}
      <div className="detail-grid">
        <section className="panel detail-main">
          <div className="panel-heading"><div><p className="eyebrow">Company research</p><h2>Company profile</h2></div><span className={`badge ${(lead.category || lead.qualificationStatus).toLowerCase()}`}>{badgeText}</span></div>
          <div className="button-row" style={{ padding: '12px 0 0' }}>
            <button className="button secondary" type="button" onClick={() => runAgent('analysis')}>Run analysis</button>
            <button className="button secondary" type="button" onClick={() => runAgent('strategy')}>Run strategy</button>
          </div>
          <p className="detail-description">{lead.description || 'No public description was extracted.'}</p>
          <div className="detail-facts"><div><span>Verified industry</span><strong>{lead.industry || 'Unverified'}</strong></div><div><span>Verified location</span><strong>{lead.location || 'Unverified'}</strong></div><div><span>Qualification score</span><strong>{isQualified ? `${lead.score}/100` : 'Not available'}</strong></div></div>

          <section className="qualification-section" aria-labelledby="qualification-heading">
            <div className="qualification-heading"><div><p className="eyebrow">Evidence-based qualification</p><h2 id="qualification-heading">{isQualified ? lead.category : badgeText}</h2></div>{isQualified && <span className="qualification-total">{lead.score}<small>/100</small></span>}</div>
            {isQualified ? <>
              <p className="qualification-summary">{lead.qualificationSummary}</p>
              <div className="qualification-dimensions">
                {lead.scoringBreakdown.map((dimension) => (
                  <article className="qualification-dimension" key={dimension.key}>
                    <div className="dimension-heading"><strong>{dimensionNames[dimension.key] || dimension.key.replaceAll('_', ' ')}</strong><span>{dimension.points}/{dimension.maximumPoints}</span></div>
                    <div className="dimension-track" role="progressbar" aria-label={dimensionNames[dimension.key] || dimension.key} aria-valuenow={dimension.points} aria-valuemin={0} aria-valuemax={dimension.maximumPoints}>
                      <span style={{ width: `${dimension.points / dimension.maximumPoints * 100}%` }} />
                    </div>
                    {dimension.explanation && <p>{dimension.explanation}</p>}
                    {dimension.evidence.length > 0 && <ul className="dimension-evidence">{dimension.evidence.map((item, index) => <li key={`${item.sourceUrl}-${index}`}><blockquote>&quot;{item.quote}&quot;</blockquote>{item.sourceUrl && <a className="source-link" href={item.sourceUrl} target="_blank" rel="noreferrer">{item.sourceUrl}</a>}<small>{item.sourceType.replaceAll('_', ' ')}</small></li>)}</ul>}
                  </article>
                ))}
              </div>
              {lead.confidenceScore != null && <p className="qualification-confidence">Confidence: {lead.confidenceScore}%</p>}
            </> : <div className="qualification-notice">
              <p>{lead.qualificationStatus === 'INSUFFICIENT_DATA'
                ? 'There is not enough verified context or company research to assign a score. This is not a COLD classification.'
                : lead.qualificationStatus === 'FAILED'
                  ? 'Qualification failed. Review the reason below and retry when ready.'
                  : 'This lead has not been qualified with the current evidence-based model.'}</p>
              {lead.legacyScore != null && <p className="legacy-score">Legacy score: {lead.legacyScore}/100 ({lead.legacyCategory || 'unclassified'}). This score uses the previous model.</p>}
            </div>}
            {lead.missingInformation.length > 0 && <div className="missing-information"><strong>Missing or unverified information</strong><ul>{lead.missingInformation.map((item) => <li key={item}>{item}</li>)}</ul></div>}
            {lead.qualificationFailureReason && <div className="failure-reason"><strong>Research or qualification issue</strong><p>{lead.qualificationFailureReason}</p></div>}
            {lead.lastQualifiedAt && <p className="qualification-timestamp">Last qualified: {new Date(lead.lastQualifiedAt).toLocaleString()}</p>}
          </section>

          <details className="qualification-context-editor">
            <summary>Qualification context</summary>
            <div className="qualification-context-fields">
              <label>Product or service description<textarea value={context.productOrServiceDescription} onChange={(e) => setContext({ ...context, productOrServiceDescription: e.target.value })} maxLength={2000} /></label>
              <div className="form-grid">
                <label>Target industries<textarea value={context.targetIndustries.join('\n')} onChange={(e) => setListContext('targetIndustries', e.target.value)} /></label>
                <label>Target locations<textarea value={context.targetLocations.join('\n')} onChange={(e) => setListContext('targetLocations', e.target.value)} /></label>
              </div>
              <label>Ideal company size<input value={context.idealCompanySize} onChange={(e) => setContext({ ...context, idealCompanySize: e.target.value })} maxLength={300} /></label>
              <label>Ideal customer profile<textarea value={context.idealCustomerProfile} onChange={(e) => setContext({ ...context, idealCustomerProfile: e.target.value })} maxLength={2000} /></label>
              <label>Target business problems<textarea value={context.targetBusinessProblems.join('\n')} onChange={(e) => setListContext('targetBusinessProblems', e.target.value)} /></label>
              <label>Mandatory criteria<textarea value={context.mandatoryCriteria.join('\n')} onChange={(e) => setListContext('mandatoryCriteria', e.target.value)} /></label>
              <label>Optional criteria<textarea value={context.optionalCriteria.join('\n')} onChange={(e) => setListContext('optionalCriteria', e.target.value)} /></label>
              <button className="button primary" type="button" onClick={requalify} disabled={requalifying}>
                {requalifying ? 'Requalifying...' : 'Requalify lead'}
              </button>
            </div>
          </details>

          <h3>Collected research</h3><p>{lead.evidence || 'No source-attributed research evidence is available.'}</p>{lead.sourceUrl && <a className="source-link" href={lead.sourceUrl} target="_blank" rel="noreferrer">{lead.sourceUrl}</a>}
          {lead.insights && <><h3>Prior insights</h3><p>{lead.insights}</p></>}
        </section>
        <aside className="panel outreach-panel">
          <div className="panel-heading"><div><p className="eyebrow">Human review required</p><h2>Outreach draft</h2></div></div>
          {lead.outreach ? <>
            <label>Subject<input value={lead.outreach.subject} onChange={(e) => setLead({...lead, outreach: {...lead.outreach!, subject: e.target.value}})} /></label>
            <label>Email body<textarea rows={13} value={lead.outreach.body} onChange={(e) => setLead({...lead, outreach: {...lead.outreach!, body: e.target.value}})} /></label>
            <div className="button-row"><button className="button secondary" type="button" onClick={saveOutreach}>Save draft</button><button className="button primary" type="button" onClick={() => { if (lead.outreach) api.patch(`/leads/${id}/outreach`, {...lead.outreach, status: 'APPROVED'}).then(({ data }) => setLead({...lead, outreach: data})).catch((err) => setError(err?.response?.data?.error || 'Unable to approve draft')); }}>Approve</button></div>
            <div className="button-row"><button className="button secondary" type="button" onClick={() => runAgent('outreach/generate')}>Generate with AI</button><button className="button secondary" type="button" onClick={() => { if (lead.outreach) api.patch(`/leads/${id}/outreach`, {...lead.outreach, status: 'REJECTED'}).then(({ data }) => setLead({...lead, outreach: data})).catch((err) => setError(err?.response?.data?.error || 'Unable to reject draft')); }}>Reject</button></div>
          </> : <div className="empty-state">No outreach draft generated.</div>}
        </aside>
      </div>
    </>
  );
}
