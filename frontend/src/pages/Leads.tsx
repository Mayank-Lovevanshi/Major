import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../api';

export type QualificationContext = {
  productOrServiceDescription: string;
  targetIndustries: string[];
  targetLocations: string[];
  idealCompanySize: string;
  idealCustomerProfile: string;
  targetBusinessProblems: string[];
  mandatoryCriteria: string[];
  optionalCriteria: string[];
};

export type QualificationEvidence = { quote: string; sourceUrl: string; sourceType: string };
export type QualificationDimension = {
  key: string;
  points: number;
  maximumPoints: number;
  explanation: string;
  evidence: QualificationEvidence[];
};

export type Lead = {
  id: number; companyName: string; domain: string; industry?: string | null; location?: string | null;
  score: number | null; category: string | null; status: string; description?: string; evidence?: string;
  insights?: string; sourceUrl?: string; qualificationStatus: string; legacyScore?: number | null;
  legacyCategory?: string | null; scoringModelVersion: string; confidenceScore?: number | null;
  qualificationSummary?: string | null; missingInformation: string[];
  scoringBreakdown: QualificationDimension[]; qualificationContext?: QualificationContext | null;
  lastQualifiedAt?: string | null; qualificationFailureReason?: string | null;
  outreach?: { id: number; subject: string; body: string; status: string };
};

export default function Leads() {
  const [leads, setLeads] = useState<Lead[]>([]);
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('ALL');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  useEffect(() => {
    api.get('/leads').then(({ data }) => setLeads(data)).catch((err) => setError(err?.response?.data?.error || 'Unable to load leads')).finally(() => setLoading(false));
  }, []);
  const filtered = useMemo(() => leads.filter((lead) => {
    const matchesQuery = `${lead.companyName} ${lead.domain} ${lead.industry || ''}`.toLowerCase().includes(query.toLowerCase());
    const matchesCategory = category === 'ALL' || lead.category === category
      || (category !== 'HOT' && category !== 'WARM' && category !== 'COLD'
        && (category === 'UNCLASSIFIED' ? lead.qualificationStatus === 'PENDING' : lead.qualificationStatus === category));
    return matchesQuery && matchesCategory;
  }), [leads, query, category]);
  const exportCsv = () => window.open(`${import.meta.env.VITE_API_URL || 'http://localhost:8080/api'}/leads/export.csv`, '_blank');
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">CRM</p><h1>Leads</h1></div><div className="button-row"><button className="button secondary" type="button" onClick={exportCsv}><span className="material-symbols-outlined">download</span>Export CSV</button><Link className="button primary" to="/pipeline"><span className="material-symbols-outlined">add</span>Discover leads</Link></div></div>
      <section className="panel">
        <div className="toolbar">
          <label className="search-box"><span className="material-symbols-outlined">search</span><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search company, domain, industry" /></label>
          <select value={category} onChange={(e) => setCategory(e.target.value)} aria-label="Lead qualification"><option value="ALL">All qualification states</option><option>HOT</option><option>WARM</option><option>COLD</option><option value="INSUFFICIENT_DATA">INSUFFICIENT DATA</option><option>FAILED</option><option value="UNCLASSIFIED">UNCLASSIFIED / LEGACY</option></select>
        </div>
        {error ? <div className="error-state">{error}</div> : loading ? <div className="loading-state">Loading leads...</div> : filtered.length === 0 ? (
          <div className="empty-state"><span className="material-symbols-outlined">groups</span><h2>No leads found</h2><p>Run a pipeline with a target URL or configure a Serper API key for discovery.</p><Link className="button primary" to="/pipeline">Run pipeline</Link></div>
        ) : (
          <div className="table-wrap"><table><thead><tr><th>Company</th><th>Verified industry</th><th>Verified location</th><th>Score</th><th>Qualification</th><th>Lead status</th><th /></tr></thead><tbody>
          {filtered.map((lead) => <tr key={lead.id}><td><Link className="company-link" to={`/leads/${lead.id}`}><strong>{lead.companyName}</strong><span>{lead.domain}</span></Link></td><td>{lead.industry || 'Unverified'}</td><td>{lead.location || 'Unverified'}</td><td>{lead.score != null ? <span className="score"><strong>{lead.score}</strong>/100</span> : lead.legacyScore != null ? <span className="legacy-score">Legacy: {lead.legacyScore}/100</span> : 'N/A'}</td><td><span className={`badge ${(lead.category || lead.qualificationStatus).toLowerCase()}`}>{lead.category || lead.qualificationStatus.replaceAll('_', ' ')}</span></td><td>{lead.status}</td><td><Link className="icon-button" to={`/leads/${lead.id}`}><span className="material-symbols-outlined">chevron_right</span></Link></td></tr>)}
          </tbody></table></div>
        )}
      </section>
    </>
  );
}
