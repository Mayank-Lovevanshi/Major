import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './auth';
import AppShell from './components/AppShell';
import Login from './pages/Login';
import Register from './pages/Register';
import Dashboard from './pages/Dashboard';
import Leads from './pages/Leads';
import Pipeline from './pages/Pipeline';
import LeadDetail from './pages/LeadDetail';
import Analytics from './pages/Analytics';
import Monitoring from './pages/Monitoring';
import WorkspacePage from './pages/WorkspacePage';
import PlaceholderPage from './pages/PlaceholderPage';

function Protected({ children }: { children: React.ReactNode }) {
  const { token, loading } = useAuth();
  if (loading) return <div className="loading-state" role="status">Verifying session...</div>;
  return token ? <AppShell>{children}</AppShell> : <Navigate to="/login" replace />;
}

function Public({ children }: { children: React.ReactNode }) {
  const { token, loading } = useAuth();
  if (loading) return <div className="loading-state" role="status">Verifying session...</div>;
  return token ? <Navigate to="/dashboard" replace /> : children;
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<Public><Login /></Public>} />
          <Route path="/register" element={<Public><Register /></Public>} />
          <Route path="/dashboard" element={<Protected><Dashboard /></Protected>} />
          <Route path="/pipeline" element={<Protected><Pipeline /></Protected>} />
          <Route path="/leads" element={<Protected><Leads /></Protected>} />
          <Route path="/leads/:id" element={<Protected><LeadDetail /></Protected>} />
          <Route path="/analytics" element={<Protected><Analytics /></Protected>} />
          <Route path="/campaigns" element={<Protected><WorkspacePage title="Campaigns" eyebrow="Outreach" icon="campaign" /></Protected>} />
          <Route path="/signals" element={<Protected><WorkspacePage title="Signals" eyebrow="Intelligence" icon="sensors" filter="HOT" /></Protected>} />
          <Route path="/opportunities" element={<Protected><WorkspacePage title="Opportunities" eyebrow="Intelligence" icon="target" filter="WARM" /></Protected>} />
          <Route path="/research" element={<Protected><WorkspacePage title="Research" eyebrow="Intelligence" icon="travel_explore" /></Protected>} />
          <Route path="/network" element={<Protected><WorkspacePage title="Network" eyebrow="Intelligence" icon="hub" /></Protected>} />
          <Route path="/monitoring" element={<Protected><Monitoring /></Protected>} />
          <Route path="/settings" element={<Protected><PlaceholderPage title="Settings" icon="settings" /></Protected>} />
          <Route path="*" element={<Navigate to="/dashboard" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
