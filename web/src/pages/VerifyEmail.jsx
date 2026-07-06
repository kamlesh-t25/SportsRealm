import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';

export default function VerifyEmail() {
  const [searchParams] = useSearchParams();
  const token = searchParams.get('token') || '';
  const [status, setStatus] = useState('loading'); // loading | success | error

  useEffect(() => {
    if (!token) {
      setStatus('error');
      return undefined;
    }
    api
      .verifyEmail(token)
      .then(() => setStatus('success'))
      .catch(() => setStatus('error'));
  }, [token]);

  return (
    <div className="auth-page layout">
      <main className="main">
        <div className="container">
          <div className="card auth-verify-card">
            {status === 'loading' && (
              <>
                <div className="auth-verify-icon">⏳</div>
                <h2 style={{ margin: '0 0 0.35rem' }}>Verifying…</h2>
                <p style={{ color: 'var(--text-muted)', margin: 0 }}>Just a moment.</p>
              </>
            )}
            {status === 'success' && (
              <>
                <div className="auth-verify-icon">✅</div>
                <h2 style={{ margin: '0 0 0.35rem' }}>Email verified</h2>
                <p style={{ color: 'var(--text-muted)', margin: '0 0 1.25rem' }}>
                  Your account is now active. Log in to get started.
                </p>
                <Link to="/login" className="btn btn-primary btn-block">
                  Log in
                </Link>
              </>
            )}
            {status === 'error' && (
              <>
                <div className="auth-verify-icon">❌</div>
                <h2 style={{ margin: '0 0 0.35rem' }}>Link invalid or expired</h2>
                <p style={{ color: 'var(--text-muted)', margin: '0 0 1.25rem' }}>
                  This verification link has expired or already been used. Log in and request a new one.
                </p>
                <Link to="/login" className="btn btn-primary btn-block">
                  Back to log in
                </Link>
              </>
            )}
          </div>
        </div>
      </main>
    </div>
  );
}
