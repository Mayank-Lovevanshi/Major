import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../api';
import { apiErrorMessage } from '../utils/apiErrors';

const PAGE_SIZE = 10;
type LeadPageResponse = {
  content: Lead[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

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
  scrapingStatus?: string | null; scrapingError?: string | null; scrapedAt?: string | null;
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
  const [exporting, setExporting] = useState(false);
  const [page, setPage] = useState(0);
  const [pageCount, setPageCount] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    api.get<LeadPageResponse>('/leads/page', {
      params: { page, size: PAGE_SIZE, query, category },
      signal: controller.signal,
    })
      .then(({ data }) => {
        setLeads(data.content);
        setPageCount(data.totalPages);
        setTotalElements(data.totalElements);
      })
      .catch((err: unknown) => {
        if (!controller.signal.aborted) setError(apiErrorMessage(err, 'Unable to load leads'));
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [page, query, category]);

  const exportCsv = async () => {
    setExporting(true);
    setError('');
    try {
      const { data } = await api.get<Blob>('/leads/export.csv', { responseType: 'blob' });
      const url = URL.createObjectURL(data);
      const link = document.createElement('a');
      link.href = url;
      link.download = 'leads.csv';
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (err: unknown) {
      setError(apiErrorMessage(err, 'Unable to export leads'));
    } finally {
      setExporting(false);
    }
  };
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">CRM</p><h1>Leads</h1></div><div className="button-row"><button className="button secondary" type="button" onClick={exportCsv} disabled={exporting}><span className="material-symbols-outlined">download</span>{exporting ? 'Exporting...' : 'Export CSV'}</button><Link className="button primary" to="/pipeline"><span className="material-symbols-outlined">add</span>Discover leads</Link></div></div>
      {error && <div className="error-state" role="alert">{error}</div>}
      <section className="panel">
        <div className="toolbar">
          <label className="search-box"><span className="material-symbols-outlined" aria-hidden="true">search</span><input aria-label="Search leads" value={query} onChange={(e) => { setQuery(e.target.value); setPage(0); setLoading(true); setError(''); }} placeholder="Search company, domain, industry" /></label>
          <select value={category} onChange={(e) => { setCategory(e.target.value); setPage(0); setLoading(true); setError(''); }} aria-label="Lead qualification"><option value="ALL">All qualification states</option><option>HOT</option><option>WARM</option><option>COLD</option><option value="INSUFFICIENT_DATA">INSUFFICIENT DATA</option><option>FAILED</option><option value="UNCLASSIFIED">UNCLASSIFIED / LEGACY</option></select>
        </div>
        {loading ? <div className="loading-state" role="status">Loading leads...</div> : leads.length === 0 ? (
          <div className="empty-state"><span className="material-symbols-outlined">groups</span><h2>No leads found</h2><p>Run a pipeline with a target URL or configure a Serper API key for discovery.</p><Link className="button primary" to="/pipeline">Run pipeline</Link></div>
        ) : (
          <>
            <div className="table-wrap"><table><thead><tr><th scope="col">Company</th><th scope="col">Verified industry</th><th scope="col">Verified location</th><th scope="col">Score</th><th scope="col">Qualification</th><th scope="col">Lead status</th><th scope="col"><span className="visually-hidden">Details</span></th></tr></thead><tbody>
            {leads.map((lead) => <tr key={lead.id}><td><Link className="company-link" to={`/leads/${lead.id}`}><strong>{lead.companyName}</strong><span>{lead.domain}</span></Link></td><td>{lead.industry || 'Unverified'}</td><td>{lead.location || 'Unverified'}</td><td>{lead.score != null ? <span className="score"><strong>{lead.score}</strong>/100</span> : lead.legacyScore != null ? <span className="legacy-score">Legacy: {lead.legacyScore}/100</span> : 'N/A'}</td><td><span className={`badge ${(lead.category || lead.qualificationStatus).toLowerCase()}`}>{lead.category || lead.qualificationStatus.replaceAll('_', ' ')}</span></td><td>{lead.status}</td><td><Link className="icon-button" to={`/leads/${lead.id}`} aria-label={`View ${lead.companyName}`}><span className="material-symbols-outlined" aria-hidden="true">chevron_right</span></Link></td></tr>)}
            </tbody></table></div>
            {pageCount > 1 && <nav className="pagination" aria-label="Lead pages">
              <span aria-live="polite">Showing {page * PAGE_SIZE + 1}-{Math.min((page + 1) * PAGE_SIZE, totalElements)} of {totalElements}</span>
              <div className="button-row">
                <button className="button secondary" type="button" onClick={() => { setPage(page - 1); setLoading(true); setError(''); }} disabled={page === 0 || loading} aria-label="Previous page">Previous</button>
                <span aria-current="page">Page {page + 1} of {pageCount}</span>
                <button className="button secondary" type="button" onClick={() => { setPage(page + 1); setLoading(true); setError(''); }} disabled={page + 1 === pageCount || loading} aria-label="Next page">Next</button>
              </div>
            </nav>}
          </>
        )}
      </section>
    </>
  );
}
