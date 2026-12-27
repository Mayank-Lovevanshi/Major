export default function PlaceholderPage({ title, icon }: { title: string; icon: string }) {
  return (
    <>
      <div className="page-heading"><div><p className="eyebrow">LeadScout-AI</p><h1>{title}</h1></div></div>
      <section className="panel"><div className="empty-state"><span className="material-symbols-outlined">{icon}</span><h2>{title} workspace</h2><p>This connected workspace is ready for the next integration. Core lead and pipeline data remains available through the dashboard.</p></div></section>
    </>
  );
}
