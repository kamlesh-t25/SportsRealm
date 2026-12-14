import { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import Avatar from './Avatar';
import NotificationBell from './NotificationBell';
import { useAuth } from '../context/AuthContext';
import { api } from '../api/client';
import { useApiToast } from '../hooks/useApiToast';

export default function Layout() {
  const { user, authReady } = useAuth();
  const { success, error: toastError } = useApiToast();
  const [navOpen, setNavOpen] = useState(false);
  const [resendLoading, setResendLoading] = useState(false);
  const [verifyDismissed, setVerifyDismissed] = useState(false);
  const location = useLocation();

  const showVerifyBanner =
    user &&
    user.emailVerified === false &&
    user.authProvider === 'LOCAL' &&
    !verifyDismissed;

  async function handleResendFromBanner() {
    setResendLoading(true);
    try {
      await api.resendVerification(user.email);
      success('Verification email sent — check your inbox.');
    } catch (err) {
      toastError(err);
    } finally {
      setResendLoading(false);
    }
  }

  useEffect(() => {
    setNavOpen(false);
  }, [location.pathname, location.search]);

  useEffect(() => {
    document.body.style.overflow = navOpen ? 'hidden' : '';
    return () => {
      document.body.style.overflow = '';
    };
  }, [navOpen]);

  function closeNav() {
    setNavOpen(false);
  }

  return (
    <div className="layout">
      <header className="header">
        <div className="container header-inner">
          <Link to="/" className="logo" onClick={closeNav}>
            <span className="logo-mark">SR</span>
            <span className="logo-text">SportRealm</span>
          </Link>

          <button
            type="button"
            className="nav-toggle"
            aria-expanded={navOpen}
            aria-label={navOpen ? 'Close menu' : 'Open menu'}
            onClick={() => setNavOpen((open) => !open)}
          >
            {navOpen ? '✕' : '☰'}
          </button>

          {navOpen ? (
            <button
              type="button"
              className="nav-backdrop"
              aria-label="Close menu"
              onClick={closeNav}
            />
          ) : null}

          <nav className={`nav ${navOpen ? 'nav-open' : ''}`}>
            <NavLink to="/" end onClick={closeNav}>
              Home
            </NavLink>
            <NavLink to="/matches" onClick={closeNav}>
              Matches
            </NavLink>
            {!authReady ? null : user ? (
              <>
                <NavLink to="/teams" onClick={closeNav}>
                  My teams
                </NavLink>
                <NavLink to="/admin" onClick={closeNav}>
                  My organizations
                </NavLink>
                <div className="nav-user">
                  <NotificationBell />
                  <Link to="/profile" className="nav-profile" onClick={closeNav}>
                    <Avatar name={user.displayName} photoUrl={user.avatarUrl ?? null} size={32} />
                    <span className="nav-profile-name">{user.displayName}</span>
                  </Link>
                </div>
              </>
            ) : (
              <NavLink to="/login" onClick={closeNav}>
                Log in
              </NavLink>
            )}
          </nav>
        </div>
      </header>
      {showVerifyBanner && (
        <div className="verify-email-banner">
          <span>
            Please verify your email address.{' '}
            <button
              type="button"
              className="linkish verify-email-banner-link"
              onClick={handleResendFromBanner}
              disabled={resendLoading}
            >
              {resendLoading ? 'Sending…' : 'Resend verification email'}
            </button>
          </span>
          <button
            type="button"
            className="verify-email-banner-close"
            aria-label="Dismiss"
            onClick={() => setVerifyDismissed(true)}
          >
            ✕
          </button>
        </div>
      )}
      <main className="main">
        <div className="container">
          <Outlet />
        </div>
      </main>
      <footer className="footer">
        <div className="container footer-inner">
          <span>SportRealm — cricket tournament &amp; live scoring for student leagues</span>
          <span className="footer-support">
            Having trouble?{' '}
            <a href="mailto:support@sportrealm.in" className="footer-support-link">
              Contact support
            </a>
          </span>
        </div>
      </footer>
    </div>
  );
}
