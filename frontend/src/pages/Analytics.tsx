import { useEffect, useState } from 'react';
import api from '../api';
import type { Lead } from './Leads';

export default function Analytics() {
  const [leads, setLeads] = useState<Lead[]>([]);
  useEffect(() => { api.get('/leads').then(({ data }) => setLeads(data)); }, []);
  const hot = leads.filter((lead) => lead.category === 'HOT').length;
  const warm = leads.filter((lead) => lead.category === 'WARM').length;
  const cold = leads.filter((lead) => lead.category === 'COLD').length;
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">Outreach performance</p><h1>Analytics</h1></div></div>
      <div className="metric-grid"><div className="metric-card"><span className="metric-icon material-symbols-outlined">query_stats</span><div><span>Total leads</span><strong>{leads.length}</strong></div></div><div className="metric-card"><span className="metric-icon material-symbols-outlined">local_fire_department</span><div><span>Hot</span><strong>{hot}</strong></div></div><div className="metric-card"><span className="metric-icon material-symbols-outlined">thermometer</span><div><span>Warm</span><strong>{warm}</strong></div></div><div className="metric-card"><span className="metric-icon material-symbols-outlined">ac_unit</span><div><span>Cold</span><strong>{cold}</strong></div></div></div>
      <section className="panel"><div className="panel-heading"><div><p className="eyebrow">Qualification</p><h2>Lead quality</h2></div></div>{leads.length ? <div className="analytics-bars">{['HOT','WARM','COLD'].map((category) => { const count = leads.filter((lead) => lead.category === category).length; return <div className="analytics-row" key={category}><span>{category}</span><div><i style={{ width: `${leads.length ? count / leads.length * 100 : 0}%` }} /></div><strong>{count}</strong></div>; })}</div> : <div className="empty-state">No analytics data available.</div>}</section>
    </>
  );
}
