import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ResponsiveContainer, BarChart, Bar, XAxis, YAxis, Tooltip } from 'recharts';
import api from '../api';
import { apiErrorMessage } from '../utils/apiErrors';

type DashboardData = {
  totalCompanies: number; qualifiedLeads: number; hotLeads: number; warmLeads: number;
  coldLeads: number; averageScore: number; industries: Record<string, number>;
};

export default function Dashboard() {
  const [data, setData] = useState<DashboardData | null>(null);
  const [error, setError] = useState('');
  useEffect(() => {
    const controller = new AbortController();
    api.get('/dashboard', { signal: controller.signal })
      .then(({ data }) => setData(data))
      .catch((err: unknown) => {
        if (!controller.signal.aborted) setError(apiErrorMessage(err, 'Unable to load dashboard'));
      });
    return () => controller.abort();
  }, []);
  if (error) return <div className="error-state">{error}</div>;
  if (!data) return <div className="loading-state">Loading dashboard...</div>;
  const industryData = Object.entries(data.industries || {}).map(([name, count]) => ({ name, count }));
  return (
    <>
      <div className="page-heading">
        <div><p className="eyebrow">Workspace overview</p><h1>Dashboard</h1></div>
        <Link className="button primary" to="/pipeline"><span className="material-symbols-outlined">rocket_launch</span>Run pipeline</Link>
      </div>
      <div className="metric-grid">
        <Metric label="Discovered companies" value={data.totalCompanies} icon="apartment" />
        <Metric label="Qualified leads" value={data.qualifiedLeads} icon="verified" />
        <Metric label="Average score" value={Math.round(data.averageScore)} icon="speed" />
        <Metric label="Hot leads" value={data.hotLeads} icon="local_fire_department" />
      </div>
      <div className="dashboard-grid">
        <section className="panel">
          <div className="panel-heading"><div><p className="eyebrow">Lead health</p><h2>Qualification distribution</h2></div></div>
          <div className="distribution">
            <Distribution label="Hot" value={data.hotLeads} tone="hot" />
            <Distribution label="Warm" value={data.warmLeads} tone="warm" />
            <Distribution label="Cold" value={data.coldLeads} tone="cold" />
          </div>
        </section>
        <section className="panel">
          <div className="panel-heading"><div><p className="eyebrow">Industries</p><h2>Industry distribution</h2></div></div>
          {industryData.length ? (
            <div className="chart"><ResponsiveContainer width="100%" height="100%">
              <BarChart data={industryData}><XAxis dataKey="name" tick={{ fontSize: 11 }} /><YAxis allowDecimals={false} /><Tooltip /><Bar dataKey="count" fill="#18181b" radius={[4,4,0,0]} /></BarChart>
            </ResponsiveContainer></div>
          ) : <div className="empty-state">No industry data yet. Run a pipeline to discover leads.</div>}
        </section>
      </div>
    </>
  );
}

function Metric({ label, value, icon }: { label: string; value: number; icon: string }) {
  return <article className="metric-card"><span className="metric-icon material-symbols-outlined">{icon}</span><div><span>{label}</span><strong>{value}</strong></div></article>;
}
function Distribution({ label, value, tone }: { label: string; value: number; tone: string }) {
  return <div className="distribution-row"><span className={`dot ${tone}`} /><span>{label}</span><strong>{value}</strong></div>;
}
