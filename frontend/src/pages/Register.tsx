import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth';

export default function Register() {
  const { register } = useAuth();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (password !== confirm) { setError('Passwords do not match'); return; }
    setLoading(true); setError('');
    try { await register(fullName, email, password); }
    catch (err: any) { setError(err?.response?.data?.error || err?.response?.data?.detail || 'Unable to create account'); }
    finally { setLoading(false); }
  };
  return (
    <main className="auth-page">
      <div className="auth-card">
        <header className="auth-header">
          <span className="brand-mark material-symbols-outlined">radar</span>
          <h1>Create workspace account</h1>
          <p>Set up your LeadScout-AI workspace.</p>
        </header>
        <form className="form-stack" onSubmit={submit}>
          {error && <div className="error-state">{error}</div>}
          <label>Full name<input value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder="Maya Lin" required /></label>
          <label>Email<input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="maya.lin@leadscout.local" required /></label>
          <label>Password<input type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Minimum 8 characters" minLength={8} required /></label>
          <label>Confirm password<input type="password" value={confirm} onChange={(e) => setConfirm(e.target.value)} required /></label>
          <button className="button primary" type="submit" disabled={loading}>{loading ? 'Creating...' : 'Create account'}</button>
        </form>
        <footer className="auth-footer">Already have an account? <Link to="/login">Sign in</Link></footer>
      </div>
    </main>
  );
}
