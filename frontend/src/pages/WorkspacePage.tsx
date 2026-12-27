import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../api';
import type { Lead } from './Leads';

type Props = {
  title: string;
  eyebrow: string;
  icon: string;
  filter?: 'HOT' | 'WARM' | 'COLD';
};

export default function WorkspacePage({ title, eyebrow, icon, filter }: Props) {
  const [leads, setLeads] = useState<Lead[]>([]);
  const [searches, setSearches] = useState<Array<{ id: number; criteria: string; status: string; discoveredCount: number }>>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    Promise.all([api.get('/leads'), api.get('/dashboard')])
      .then(([leadResponse, dashboardResponse]) => {
        setLeads(leadResponse.data);
        setSearches(dashboardResponse.data.recentSearches || []);
      })
      .catch((err) => setError(err?.response?.data?.error || `Unable to load ${title}`))
      .finally(() => setLoading(false));
  }, [title]);

  const filtered = filter ? leads.filter((lead) => lead.category === filter) : leads;
  return (
    <>
      <div className="page-heading">
        <div><p className="eyebrow">{eyebrow}</p><h1>{title}</h1></div>
        <Link className="button primary" to="/pipeline"><span className="material-symbols-outlined">rocket_launch</span>Run pipeline</Link>
      </div>
      {error ? <div className="error-state">{error}</div> : loading ? <div className="loading-state">Loading workspace...</div> : (
        <section className="panel">
          <div className="panel-heading">
            <div><p className="eyebrow">Connected data</p><h2>{title === 'Monitoring' ? 'Recent agent and search activity' : 'Workspace records'}</h2></div>
            <span className="material-symbols-outlined">{icon}</span>
          </div>
          {title === 'Monitoring' ? (
            searches.length ? <div className="table-wrap"><table><thead><tr><th>Search</th><th>Status</th><th>Discovered</th></tr></thead><tbody>{searches.map((search) => <tr key={search.id}><td>{search.criteria}</td><td>{search.status}</td><td>{search.discoveredCount}</td></tr>)}</tbody></table></div> :
              <div className="empty-state"><span className="material-symbols-outlined">monitoring</span><h2>No execution history</h2><p>Run a pipeline to begin monitoring.</p></div>
          ) : filtered.length ? (
            <div className="table-wrap"><table><thead><tr><th>Company</th><th>Qualification</th><th>Score</th><th>Lead status</th><th /></tr></thead><tbody>{filtered.slice(0, 20).map((lead) => <tr key={lead.id}><td><Link className="company-link" to={`/leads/${lead.id}`}><strong>{lead.companyName}</strong><span>{lead.domain}</span></Link></td><td><span className={`badge ${(lead.category || lead.qualificationStatus).toLowerCase()}`}>{lead.category || lead.qualificationStatus.replaceAll('_', ' ')}</span></td><td>{lead.score != null ? `${lead.score}/100` : lead.legacyScore != null ? `Legacy ${lead.legacyScore}/100` : 'Not scored'}</td><td>{lead.status}</td><td><Link className="icon-button" to={`/leads/${lead.id}`}><span className="material-symbols-outlined">chevron_right</span></Link></td></tr>)}</tbody></table></div>
          ) : (
            <div className="empty-state"><span className="material-symbols-outlined">{icon}</span><h2>No records available</h2><p>Run the discovery pipeline to populate this workspace.</p></div>
          )}
        </section>
      )}
    </>
  );
}
