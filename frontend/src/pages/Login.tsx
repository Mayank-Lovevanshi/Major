import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth';

export default function Login() {
  const { login } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setLoading(true); setError('');
    try { await login(email, password); }
    catch (err: any) { setError(err?.response?.data?.error || 'Unable to sign in'); }
    finally { setLoading(false); }
  };
  return (
    <main className="auth-page">
      <div className="auth-card">
        <header className="auth-header">
          <span className="brand-mark material-symbols-outlined">radar</span>
          <h1>Sign in to LeadScout-AI</h1>
          <p>Access your local B2B lead intelligence workspace.</p>
        </header>
        <form className="form-stack" onSubmit={submit}>
          {error && <div className="error-state">{error}</div>}
          <label>Email<input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="maya.lin@leadscout.local" required /></label>
          <label>Password<input type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Enter your password" required /></label>
          <button className="button primary" type="submit" disabled={loading}>{loading ? 'Signing in...' : 'Sign in'}</button>
        </form>
        <footer className="auth-footer">New to LeadScout-AI? <Link to="/register">Create an account</Link></footer>
      </div>
    </main>
  );
}
