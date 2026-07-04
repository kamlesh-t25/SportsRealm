import { useState } from 'react';
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import GoogleSignIn from '../components/GoogleSignIn';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useApiToast } from '../hooks/useApiToast';

export default function Auth() {
  const { login, register, loginWithGoogle, isAuthenticated, authReady } = useAuth();
  const { error: toastError, success } = useApiToast();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const redirectTo = searchParams.get('redirect') || '/';
  const mode = searchParams.get('mode') === 'signup' ? 'signup' : 'login';

  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [pendingVerification, setPendingVerification] = useState(null);
  const [resendLoading, setResendLoading] = useState(false);

  if (authReady && isAuthenticated && !pendingVerification) {
    const safeRedirect = redirectTo.startsWith('/') && !redirectTo.startsWith('//') && !redirectTo.startsWith('/login') ? redirectTo : '/';
    return <Navigate to={safeRedirect} replace />;
  }

  function setMode(next) {
    const params = new URLSearchParams(searchParams);
    if (next === 'signup') params.set('mode', 'signup');
    else params.delete('mode');
    setSearchParams(params, { replace: true });
  }

  async function onSubmit(e) {
    e.preventDefault();
    setLoading(true);
    try {
      if (mode === 'signup') {
        await register(email, password, displayName);
        setPendingVerification(email);
      } else {
        await login(email, password);
        navigate(redirectTo.startsWith('/') && !redirectTo.startsWith('//') && !redirectTo.startsWith('/login') ? redirectTo : '/');
      }
    } catch (err) {
      toastError(err);
    } finally {
      setLoading(false);
    }
  }

  async function handleResend() {
    if (!pendingVerification) return;
    setResendLoading(true);
    try {
      await api.resendVerification(pendingVerification);
      success('Verification email resent — check your inbox.');
    } catch (err) {
      toastError(err);
    } finally {
      setResendLoading(false);
    }
  }

  async function onGoogle(idToken) {
    setLoading(true);
    try {
      await loginWithGoogle(idToken);
      navigate(redirectTo.startsWith('/') && !redirectTo.startsWith('//') && !redirectTo.startsWith('/login') ? redirectTo : '/');
    } catch (err) {
      toastError(err);
    } finally {
      setLoading(false);
    }
  }

  if (pendingVerification) {
    return (
      <div className="auth-page layout">
        <main className="main">
          <div className="container">
            <div className="card auth-verify-card">
              <div className="auth-verify-icon">✉️</div>
              <h2 style={{ margin: '0 0 0.35rem' }}>Check your email</h2>
              <p style={{ color: 'var(--text-muted)', margin: '0 0 1.25rem' }}>
                We sent a verification link to <strong>{pendingVerification}</strong>. Click it to activate your account.
              </p>
              <button
                type="button"
                className="btn btn-primary btn-block"
                onClick={() => navigate('/login')}
              >
                Go to log in
              </button>
              <p className="field-hint" style={{ marginTop: '1rem', textAlign: 'center' }}>
                Didn't receive it?{' '}
                <button
                  type="button"
                  className="linkish"
                  onClick={handleResend}
                  disabled={resendLoading}
                >
                  {resendLoading ? 'Sending…' : 'Resend verification email'}
                </button>
              </p>
            </div>
          </div>
        </main>
      </div>
    );
  }

  return (
    <div className="auth-page layout">
      <main className="main">
        <div className="container">
      <div className="card">
        <h2 style={{ marginTop: 0, marginBottom: '0.25rem' }}>SportRealm</h2>
        <p style={{ color: 'var(--text-muted)', marginBottom: '1.25rem' }}>
          {mode === 'signup' ? 'Create your account' : 'Welcome back'}
        </p>
        <div className="auth-tabs">
          <button
            type="button"
            className={mode === 'login' ? 'active' : ''}
            onClick={() => setMode('login')}
          >
            Log in
          </button>
          <button
            type="button"
            className={mode === 'signup' ? 'active' : ''}
            onClick={() => setMode('signup')}
          >
            Sign up
          </button>
        </div>

        <GoogleSignIn onSuccess={onGoogle} onError={(msg) => toastError(msg)} />

        <div className="divider-text">or continue with email</div>

        <form onSubmit={onSubmit}>
          {mode === 'signup' && (
            <div className="field">
              <label htmlFor="name">Full name</label>
              <input
                id="name"
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                autoComplete="name"
                required
              />
            </div>
          )}
          <div className="field">
            <label htmlFor="email">Email</label>
            <input
              id="email"
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              autoComplete="email"
              required
            />
          </div>
          <div className="field">
            <label htmlFor="password">Password</label>
            <input
              id="password"
              type="password"
              minLength={mode === 'signup' ? 8 : undefined}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoComplete={mode === 'signup' ? 'new-password' : 'current-password'}
              required
            />
            {mode === 'signup' && (
              <p className="field-hint">Use a valid email and at least 8 characters.</p>
            )}
          </div>
          <button type="submit" className="btn btn-primary btn-block" disabled={loading}>
            {loading
              ? mode === 'signup'
                ? 'Creating account…'
                : 'Logging in…'
              : mode === 'signup'
                ? 'Create account'
                : 'Log in'}
          </button>
        </form>
      </div>
        </div>
      </main>
    </div>
  );
}
