import { useState, type ReactNode } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { useAuth } from '../auth';

export default function AppShell({ children }: { children: ReactNode }) {
  const { user, logout } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);
  const nav = [
    ['Dashboard', '/dashboard', 'dashboard'],
    ['Leads', '/leads', 'groups'],
    ['Run Pipeline', '/pipeline', 'rocket_launch'],
    ['Analytics', '/analytics', 'analytics'],
    ['Campaigns', '/campaigns', 'campaign'],
    ['Signals', '/signals', 'sensors'],
    ['Monitoring', '/monitoring', 'monitoring'],
  ] as const;

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-inner">
          <Link className="brand" to="/dashboard">
            <span className="brand-mark material-symbols-outlined">radar</span>
            <span>LeadScout-AI</span>
          </Link>
          <nav className="desktop-nav" aria-label="Primary navigation">
            {nav.map(([label, path, icon]) => (
              <NavLink key={path} to={path} className={({ isActive }) => isActive ? 'nav-item active' : 'nav-item'}>
                <span className="material-symbols-outlined">{icon}</span>
                {label}
              </NavLink>
            ))}
          </nav>
          <div className="user-actions">
            <Link to="/settings" className="avatar" title={user?.fullName}>
              {user?.fullName?.split(' ').map((part) => part[0]).join('').slice(0, 2).toUpperCase()}
            </Link>
            <button className="icon-button" type="button" aria-label="Sign out" onClick={logout} title="Sign out">
              <span className="material-symbols-outlined">logout</span>
            </button>
            <button className="icon-button mobile-menu" type="button" aria-label="Toggle menu" onClick={() => setMobileOpen(!mobileOpen)}>
              <span className="material-symbols-outlined">menu</span>
            </button>
          </div>
        </div>
        {mobileOpen && (
          <nav className="mobile-nav" aria-label="Mobile navigation">
            {nav.map(([label, path]) => <NavLink key={path} to={path} onClick={() => setMobileOpen(false)}>{label}</NavLink>)}
          </nav>
        )}
      </header>
      <main className="page-frame">{children}</main>
    </div>
  );
}
