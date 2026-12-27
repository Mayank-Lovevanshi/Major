import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../api';

export type Lead = {
  id: number; companyName: string; domain: string; industry?: string; location?: string;
  score: number; category: string; status: string; description?: string; evidence?: string;
  insights?: string; sourceUrl?: string;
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
    return matchesQuery && (category === 'ALL' || lead.category === category);
  }), [leads, query, category]);
  const exportCsv = () => window.open(`${import.meta.env.VITE_API_URL || 'http://localhost:8080/api'}/leads/export.csv`, '_blank');
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">CRM</p><h1>Leads</h1></div><div className="button-row"><button className="button secondary" type="button" onClick={exportCsv}><span className="material-symbols-outlined">download</span>Export CSV</button><Link className="button primary" to="/pipeline"><span className="material-symbols-outlined">add</span>Discover leads</Link></div></div>
      <section className="panel">
        <div className="toolbar">
          <label className="search-box"><span className="material-symbols-outlined">search</span><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search company, domain, industry" /></label>
          <select value={category} onChange={(e) => setCategory(e.target.value)} aria-label="Lead category"><option>ALL</option><option>HOT</option><option>WARM</option><option>COLD</option></select>
        </div>
        {error ? <div className="error-state">{error}</div> : loading ? <div className="loading-state">Loading leads...</div> : filtered.length === 0 ? (
          <div className="empty-state"><span className="material-symbols-outlined">groups</span><h2>No leads found</h2><p>Run a pipeline with a target URL or configure a Serper API key for discovery.</p><Link className="button primary" to="/pipeline">Run pipeline</Link></div>
        ) : (
          <div className="table-wrap"><table><thead><tr><th>Company</th><th>Industry</th><th>Location</th><th>Score</th><th>Category</th><th>Status</th><th /></tr></thead><tbody>
            {filtered.map((lead) => <tr key={lead.id}><td><Link className="company-link" to={`/leads/${lead.id}`}><strong>{lead.companyName}</strong><span>{lead.domain}</span></Link></td><td>{lead.industry || 'Unknown'}</td><td>{lead.location || 'Unknown'}</td><td><span className="score"><strong>{lead.score}</strong>/100</span></td><td><span className={`badge ${lead.category.toLowerCase()}`}>{lead.category}</span></td><td>{lead.status}</td><td><Link className="icon-button" to={`/leads/${lead.id}`}><span className="material-symbols-outlined">chevron_right</span></Link></td></tr>)}
          </tbody></table></div>
        )}
      </section>
    </>
  );
}
