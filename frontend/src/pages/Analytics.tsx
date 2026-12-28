import { useEffect, useState } from 'react';
import {
  Bar,
  BarChart,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import api from '../api';
import type { Lead } from './Leads';

const TIER_COLORS: Record<string, string> = {
  HOT: '#dc2626',
  WARM: '#d97706',
  COLD: '#2563eb',
};

export default function Analytics() {
  const [leads, setLeads] = useState<Lead[]>([]);
  useEffect(() => {
    api.get('/leads').then(({ data }) => setLeads(data));
  }, []);

  const hot = leads.filter((lead) => lead.category === 'HOT').length;
  const warm = leads.filter((lead) => lead.category === 'WARM').length;
  const cold = leads.filter((lead) => lead.category === 'COLD').length;
  const qualifiedCount = leads.filter((lead) => lead.qualificationStatus === 'QUALIFIED').length;
  const needsResearch = leads.filter((lead) => lead.qualificationStatus === 'INSUFFICIENT_DATA').length;

  const tierData = [
    { name: 'HOT', value: hot },
    { name: 'WARM', value: warm },
    { name: 'COLD', value: cold },
  ].filter((d) => d.value > 0);

  const industryMap: Record<string, number> = {};
  for (const lead of leads) {
    const key = lead.industry || 'Unspecified';
    industryMap[key] = (industryMap[key] || 0) + 1;
  }
  const industryData = Object.entries(industryMap).map(([name, count]) => ({ name, count }));

  return (
    <>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Outreach performance</p>
          <h1>Analytics</h1>
        </div>
      </div>
      <div className="metric-grid">
        <div className="metric-card"><span className="metric-icon material-symbols-outlined">query_stats</span><div><span>Total leads</span><strong>{leads.length}</strong></div></div>
        <div className="metric-card"><span className="metric-icon material-symbols-outlined">local_fire_department</span><div><span>Hot</span><strong>{hot}</strong></div></div>
        <div className="metric-card"><span className="metric-icon material-symbols-outlined">thermometer</span><div><span>Warm</span><strong>{warm}</strong></div></div>
        <div className="metric-card"><span className="metric-icon material-symbols-outlined">ac_unit</span><div><span>Cold</span><strong>{cold}</strong></div></div>
        <div className="metric-card"><span className="metric-icon material-symbols-outlined">manage_search</span><div><span>Needs more research</span><strong>{needsResearch}</strong></div></div>
      </div>
      <div className="dashboard-grid">
        <section className="panel">
          <div className="panel-heading"><div><p className="eyebrow">Qualification</p><h2>Lead quality</h2></div></div>
          {qualifiedCount && tierData.length ? (
            <div className="chart">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={tierData} dataKey="value" nameKey="name" cx="50%" cy="50%" outerRadius={80} label>
                    {tierData.map((entry) => (
                      <Cell key={entry.name} fill={TIER_COLORS[entry.name] || '#18181b'} />
                    ))}
                  </Pie>
                  <Tooltip />
                </PieChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <div className="empty-state">
              {leads.length ? 'No qualified lead scores available yet. Insufficient research is tracked separately.' : 'No analytics data available.'}
            </div>
          )}
        </section>
        <section className="panel">
          <div className="panel-heading"><div><p className="eyebrow">Distribution</p><h2>By industry</h2></div></div>
          {industryData.length ? (
            <div className="chart">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={industryData}>
                  <XAxis dataKey="name" tick={{ fontSize: 11 }} />
                  <YAxis allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="count" fill="#18181b" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <div className="empty-state">No industry data available.</div>
          )}
        </section>
      </div>
    </>
  );
}
