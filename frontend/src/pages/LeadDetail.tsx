import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import api from '../api';
import type { Lead, QualificationContext } from './Leads';
import { apiErrorMessage } from '../utils/apiErrors';

type EvidenceCitation = { id: string; sourceUrl: string; quote: string };
type ClaimCitation = { field: string; text: string; citations: EvidenceCitation[] };
type AnalysisResult = {
  businessSummary: string; industry: string; products: string[]; services: string[];
  businessModel: string; targetMarket: string; businessSignals: string[];
  potentialChallenges: string[]; potentialRequirements: string[];
  claimCitations: ClaimCitation[]; resultVersion: number;
};
type StrategyResult = {
  painPoints: string[]; relevance: string; supportingEvidence: string[];
  recommendedRole: string; outreachStrategy: string; communicationAngle: string;
  confidence: number; claimCitations: ClaimCitation[]; resultVersion: number;
};
type OutreachVersion = { version: number; createdAt: string; subject: string; body: string };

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
  const [loadError, setLoadError] = useState<{ requestKey: string; message: string } | null>(null);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [activeAction, setActiveAction] = useState('');
  const [analysis, setAnalysis] = useState<AnalysisResult | null>(null);
  const [strategy, setStrategy] = useState<StrategyResult | null>(null);
  const [outreachHistory, setOutreachHistory] = useState<OutreachVersion[]>([]);
  const [historyError, setHistoryError] = useState('');
  const requestKey = `${id}:${reloadKey}`;

  useEffect(() => {
    let active = true;
    api.get<Lead>(`/leads/${id}`).then(({ data }) => {
      if (!active) return;
      setLead(data);
      setContext(data.qualificationContext || emptyContext);
      if (data.outreach) {
        api.get<OutreachVersion[]>(`/leads/${id}/outreach/versions`)
          .then(({ data: versions }) => { if (active) setOutreachHistory(versions); })
          .catch((err: unknown) => {
            if (active) setHistoryError(apiErrorMessage(err, 'Unable to load outreach history'));
          });
      }
    }).catch((err: unknown) => {
      if (active) setLoadError({ requestKey, message: apiErrorMessage(err, 'Unable to load lead') });
    });
    return () => { active = false; };
  }, [id, reloadKey, requestKey]);

  const updateStatus = async (status: string) => {
    setActiveAction('status');
    setError('');
    setSaved('');
    try {
      const { data } = await api.patch<Lead>(`/leads/${id}/status`, { status });
      setLead(data);
      setSaved('Status updated');
    } catch (err: unknown) {
      setError(apiErrorMessage(err, 'Unable to update status'));
    } finally {
      setActiveAction('');
    }
  };

  const saveOutreach = async () => {
    if (!lead?.outreach) return;
    setActiveAction('outreach-save');
    setError('');
    setSaved('');
    try {
      const { data } = await api.patch(`/leads/${id}/outreach`, lead.outreach);
      setLead({ ...lead, outreach: data });
      setSaved('Outreach draft saved');
    } catch (err: unknown) {
      setError(apiErrorMessage(err, 'Unable to save draft'));
    } finally {
      setActiveAction('');
    }
  };

  const refreshOutreachHistory = async () => {
    try {
      const { data } = await api.get<OutreachVersion[]>(`/leads/${id}/outreach/versions`);
      setOutreachHistory(data);
      setHistoryError('');
    } catch (err: unknown) {
      setHistoryError(apiErrorMessage(err, 'Unable to refresh outreach history'));
    }
  };

  const runAgent = async (agent: 'analysis' | 'strategy' | 'outreach/generate') => {
    if (!lead || activeAction) return;
    setActiveAction(agent);
    setSaved('');
    setError('');
    try {
      if (agent === 'outreach/generate') {
        const { data } = await api.post<Lead['outreach'] & { resultVersion: number }>(`/leads/${id}/outreach/generate`);
        setLead({ ...lead, outreach: {
          id: data.id, subject: data.subject, body: data.body, status: data.status,
        } });
        await refreshOutreachHistory();
      } else if (agent === 'analysis') {
        const { data } = await api.post<AnalysisResult>(`/leads/${id}/analysis`);
        setAnalysis(data);
        setLead({ ...lead, insights: data.businessSummary });
      } else {
        const { data } = await api.post<StrategyResult>(`/leads/${id}/strategy`);
        setStrategy(data);
      }
      setSaved(agent === 'analysis' ? 'Company analysis completed' : agent === 'strategy' ? 'Strategy completed' : 'Outreach draft generated');
    } catch (err: unknown) {
      setError(apiErrorMessage(err, 'Agent execution failed'));
    } finally {
      setActiveAction('');
    }
  };

  const requalify = async () => {
    if (!lead || activeAction) return;
    setActiveAction('requalify');
    setSaved('');
    setError('');
    try {
      const { data } = await api.post<Lead>(`/leads/${id}/qualification`, context);
      setLead(data);
      setContext(data.qualificationContext || context);
      setSaved(data.qualificationStatus === 'QUALIFIED'
        ? 'Lead requalified'
        : `Qualification status: ${data.qualificationStatus.replaceAll('_', ' ')}`);
    } catch (err: unknown) {
      setError(apiErrorMessage(err, 'Unable to requalify lead'));
    } finally {
      setActiveAction('');
    }
  };

  const updateOutreachStatus = async (status: 'APPROVED' | 'REJECTED') => {
    if (!lead?.outreach || activeAction) return;
    setActiveAction(`outreach-${status.toLowerCase()}`);
    setError('');
    setSaved('');
    try {
      const { data } = await api.patch(`/leads/${id}/outreach`, { ...lead.outreach, status });
      setLead({ ...lead, outreach: data });
      setSaved(status === 'APPROVED' ? 'Outreach draft approved' : 'Outreach draft rejected');
    } catch (err: unknown) {
      setError(apiErrorMessage(err, `Unable to ${status.toLowerCase()} draft`));
    } finally {
      setActiveAction('');
    }
  };

  const setListContext = (field: 'targetIndustries' | 'targetLocations' | 'targetBusinessProblems' | 'mandatoryCriteria' | 'optionalCriteria', value: string) => {
    setContext({ ...context, [field]: splitList(value) });
  };

  const loading = !lead || lead.id !== Number(id);
  const currentLoadError = loadError?.requestKey === requestKey ? loadError.message : '';
  if (currentLoadError && loading) return <div className="error-state" role="alert">{currentLoadError}<button className="button secondary" type="button" onClick={() => { setLoadError(null); setReloadKey(reloadKey + 1); }}>Retry</button></div>;
  if (loading) return <div className="loading-state" role="status">Loading lead...</div>;
  const isQualified = lead.qualificationStatus === 'QUALIFIED' && lead.score != null && lead.category != null;
  const badgeText = isQualified ? lead.category! : lead.qualificationStatus.replaceAll('_', ' ');

  return (
    <>
      <div className="breadcrumb"><Link to="/leads">Leads</Link><span>/</span><span>{lead.companyName}</span></div>
      <div className="page-heading"><div><p className="eyebrow">{lead.domain}</p><h1>{lead.companyName}</h1></div><label className="status-control">Lead status<select value={lead.status} disabled={activeAction !== ''} onChange={(e) => updateStatus(e.target.value)}><option>NEW</option><option>CONTACTED</option><option>QUALIFIED</option><option>REJECTED</option></select></label></div>
      {error && <div className="error-state" role="alert">{error}</div>}
      {saved && <div className="success-state" role="status">{saved}</div>}
      <div className="detail-grid">
        <section className="panel detail-main">
          <div className="panel-heading"><div><p className="eyebrow">Company research</p><h2>Company profile</h2></div><span className={`badge ${(lead.category || lead.qualificationStatus).toLowerCase()}`}>{badgeText}</span></div>
          <div className="button-row" style={{ padding: '12px 0 0' }}>
            <button className="button secondary" type="button" onClick={() => runAgent('analysis')} disabled={activeAction !== ''} aria-busy={activeAction === 'analysis'}>{activeAction === 'analysis' ? 'Analyzing...' : 'Run analysis'}</button>
            <button className="button secondary" type="button" onClick={() => runAgent('strategy')} disabled={activeAction !== ''} aria-busy={activeAction === 'strategy'}>{activeAction === 'strategy' ? 'Generating strategy...' : 'Run strategy'}</button>
          </div>
          {(analysis || strategy) && <section className="ai-results" aria-live="polite" aria-label="AI results">
            {analysis && <article className="ai-result-card">
              <div className="ai-result-heading"><h3>Company analysis</h3><span>Version {analysis.resultVersion}</span></div>
              <p>{analysis.businessSummary}</p>
              <dl className="ai-result-facts">
                <div><dt>Industry</dt><dd>{analysis.industry || 'Not identified'}</dd></div>
                <div><dt>Business model</dt><dd>{analysis.businessModel || 'Not identified'}</dd></div>
                <div><dt>Target market</dt><dd>{analysis.targetMarket || 'Not identified'}</dd></div>
              </dl>
              <ResultList title="Products" items={analysis.products} />
              <ResultList title="Services" items={analysis.services} />
              <ResultList title="Business signals" items={analysis.businessSignals} />
              <ResultList title="Potential challenges" items={analysis.potentialChallenges} />
              <ResultList title="Potential requirements" items={analysis.potentialRequirements} />
              <CitationList citations={analysis.claimCitations} />
            </article>}
            {strategy && <article className="ai-result-card">
              <div className="ai-result-heading"><h3>Recommended strategy</h3><span>Version {strategy.resultVersion}</span></div>
              <p>{strategy.relevance}</p>
              <dl className="ai-result-facts">
                <div><dt>Recommended role</dt><dd>{strategy.recommendedRole || 'Not identified'}</dd></div>
                <div><dt>Confidence</dt><dd>{strategy.confidence}%</dd></div>
                <div><dt>Communication angle</dt><dd>{strategy.communicationAngle || 'Not identified'}</dd></div>
              </dl>
              <ResultList title="Pain points" items={strategy.painPoints} />
              <ResultList title="Supporting evidence" items={strategy.supportingEvidence} />
              <ResultList title="Outreach strategy" items={[strategy.outreachStrategy]} />
              <CitationList citations={strategy.claimCitations} />
            </article>}
          </section>}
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
              <button className="button primary" type="button" onClick={requalify} disabled={activeAction !== ''}>
                {activeAction === 'requalify' ? 'Requalifying...' : 'Requalify lead'}
              </button>
            </div>
          </details>

          <h3>Collected research</h3><p>{lead.evidence || 'No source-attributed research evidence is available.'}</p>{lead.sourceUrl && <a className="source-link" href={lead.sourceUrl} target="_blank" rel="noreferrer">{lead.sourceUrl}</a>}
          <div className="failure-reason"><strong>Website scraping: {lead.scrapingStatus || 'NOT_ATTEMPTED'}</strong>{lead.scrapingError && <p>{lead.scrapingError}</p>}{lead.scrapedAt && <small>Last attempted: {new Date(lead.scrapedAt).toLocaleString()}</small>}</div>
          {lead.insights && <><h3>Prior insights</h3><p>{lead.insights}</p></>}
        </section>
        <aside className="panel outreach-panel">
          <div className="panel-heading"><div><p className="eyebrow">Human review required</p><h2>Outreach draft</h2></div></div>
          {lead.outreach ? <>
            <div className="outreach-status" role="status">
              <span className={`badge ${lead.outreach.status.toLowerCase()}`}>{lead.outreach.status.replaceAll('_', ' ')}</span>
              {outreachHistory[0] && <span>Latest AI version {outreachHistory[0].version}</span>}
            </div>
            <label>Subject<input value={lead.outreach.subject} onChange={(e) => setLead({...lead, outreach: {...lead.outreach!, subject: e.target.value}})} /></label>
            <label>Email body<textarea rows={13} value={lead.outreach.body} onChange={(e) => setLead({...lead, outreach: {...lead.outreach!, body: e.target.value}})} /></label>
            <div className="button-row">
              <button className="button secondary" type="button" onClick={saveOutreach} disabled={activeAction !== ''}>{activeAction === 'outreach-save' ? 'Saving...' : 'Save draft'}</button>
              <button className="button primary" type="button" onClick={() => updateOutreachStatus('APPROVED')} disabled={activeAction !== '' || lead.outreach.status === 'APPROVED'}>{activeAction === 'outreach-approved' ? 'Approving...' : 'Approve'}</button>
            </div>
            <div className="button-row">
              <button className="button secondary" type="button" onClick={() => runAgent('outreach/generate')} disabled={activeAction !== ''}>{activeAction === 'outreach/generate' ? 'Generating...' : 'Generate with AI'}</button>
              <button className="button secondary" type="button" onClick={() => updateOutreachStatus('REJECTED')} disabled={activeAction !== '' || lead.outreach.status === 'REJECTED'}>{activeAction === 'outreach-rejected' ? 'Rejecting...' : 'Reject'}</button>
            </div>
            {historyError && <div className="error-state" role="alert">{historyError}</div>}
            <details className="outreach-history">
              <summary>AI draft history ({outreachHistory.length})</summary>
              {outreachHistory.length === 0 ? <p>No generated versions yet.</p> : <ol>
                {outreachHistory.map((version) => <li key={version.version}>
                  <div><strong>Version {version.version}</strong><time dateTime={version.createdAt}>{new Date(version.createdAt).toLocaleString()}</time></div>
                  <p><strong>Subject:</strong> {version.subject}</p>
                  <p>{version.body}</p>
                </li>)}
              </ol>}
            </details>
          </> : <div className="empty-state">
            <p>No outreach draft generated.</p>
            <button className="button secondary" type="button" onClick={() => runAgent('outreach/generate')} disabled={activeAction !== ''} aria-busy={activeAction === 'outreach/generate'}>
              {activeAction === 'outreach/generate' ? 'Generating...' : 'Generate with AI'}
            </button>
          </div>}
        </aside>
      </div>
    </>
  );
}

function ResultList({ title, items }: { title: string; items: string[] }) {
  if (items.length === 0) return null;
  return <div className="ai-result-list"><h4>{title}</h4><ul>{items.map((item, index) => <li key={`${title}-${index}`}>{item}</li>)}</ul></div>;
}

function CitationList({ citations }: { citations: ClaimCitation[] }) {
  const sources = citations.flatMap((claim) => claim.citations.map((citation) => ({ claim: claim.field, ...citation })));
  if (sources.length === 0) return null;
  return <div className="ai-citations"><h4>Evidence sources</h4><ul>{sources.map((source, index) => <li key={`${source.id}-${index}`}>
    <strong>{source.claim.replaceAll('_', ' ')}:</strong> “{source.quote}”{' '}
    <a className="source-link" href={source.sourceUrl} target="_blank" rel="noreferrer">{source.sourceUrl}</a>
  </li>)}</ul></div>;
}
