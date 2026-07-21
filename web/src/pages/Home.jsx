import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import MatchCard from '../components/MatchCard';

export default function Home() {
  const { user, isAuthenticated } = useAuth();
  const [live, setLive] = useState([]);
  const [liveLoading, setLiveLoading] = useState(true);
  const [myMatches, setMyMatches] = useState([]);
  const [tournamentChip, setTournamentChip] = useState('');

  const tournamentChips = useMemo(() => {
    const map = new Map();
    live.forEach((m) => {
      if (m.tournamentId && m.tournamentName) {
        map.set(String(m.tournamentId), m.tournamentName);
      }
    });
    return [...map.entries()].map(([id, name]) => ({ id, name }));
  }, [live]);

  const visibleLive = useMemo(() => {
    if (!tournamentChip) return live;
    return live.filter((m) => String(m.tournamentId) === tournamentChip);
  }, [live, tournamentChip]);

  // Reset stale chip when its tournament drops out of live list
  useEffect(() => {
    if (tournamentChip && !tournamentChips.some((t) => t.id === tournamentChip)) {
      setTournamentChip('');
    }
  }, [tournamentChips, tournamentChip]);

  const nextMatch = useMemo(() => {
    const priority = ['LIVE', 'INNINGS_BREAK', 'SUPER_OVER_BREAK', 'RESULT_PENDING', 'SCHEDULED'];
    for (const status of priority) {
      const found = myMatches.find((m) => m.status === status);
      if (found) return found;
    }
    return myMatches[0] || null;
  }, [myMatches]);

  useEffect(() => {
    setLiveLoading(true);
    api.publicLive()
      .then(setLive)
      .catch(() => setLive([]))
      .finally(() => setLiveLoading(false));
    const timer = setInterval(() => {
      api.publicLive().then(setLive).catch(() => {});
    }, 15000);
    return () => clearInterval(timer);
  }, []);

  useEffect(() => {
    if (!isAuthenticated) return;
    api.myMatches().then(setMyMatches).catch(() => setMyMatches([]));
  }, [isAuthenticated]);

  return (
    <>
      <section className="hero">
        <h1>Live cricket scores &amp; tournaments</h1>
        <p className="hero-sub">
          Follow matches ball by ball, run your league, and score live from the pad.
        </p>
        <div className="hero-actions">
          {isAuthenticated ? (
            <>
              <Link to="/admin" className="btn btn-primary">
                My organizations
              </Link>
              {nextMatch ? (
                <>
                  <Link to={`/score/${nextMatch.id}`} className="btn btn-secondary">
                    Score my next match
                  </Link>
                  <Link to={`/matches/${nextMatch.id}`} className="btn btn-secondary">
                    View match
                  </Link>
                </>
              ) : null}
              <Link to="/matches?mine=1" className="btn btn-secondary">
                My matches
              </Link>
              {!nextMatch && (
                <Link to="/teams" className="btn btn-secondary">
                  Join a team
                </Link>
              )}
            </>
          ) : (
            <>
              <Link to="/login" className="btn btn-primary">
                Get started
              </Link>
              <Link to="/matches" className="btn btn-secondary">
                Browse matches
              </Link>
            </>
          )}
        </div>
      </section>

      <section className="section">
        <div className="section-header">
          <h2 className="section-title">Live now</h2>
          <Link to="/matches?period=live" className="section-link">
            View all matches
          </Link>
        </div>

        {tournamentChips.length > 1 && (
          <div className="tournament-chip-scroll" role="tablist" aria-label="Tournaments">
            <button
              type="button"
              className={`tournament-chip${tournamentChip === '' ? ' active' : ''}`}
              onClick={() => setTournamentChip('')}
            >
              All
            </button>
            {tournamentChips.map((t) => (
              <button
                key={t.id}
                type="button"
                className={`tournament-chip${tournamentChip === t.id ? ' active' : ''}`}
                onClick={() => setTournamentChip(t.id)}
              >
                {t.name}
              </button>
            ))}
          </div>
        )}

        {liveLoading ? (
          <div className="match-scroll-row" style={{ marginTop: '1rem' }}>
            {[1, 2, 3].map((i) => (
              <div key={i} className="match-card card match-card-scroll" style={{ minHeight: '140px', opacity: 0.4 }} />
            ))}
          </div>
        ) : visibleLive.length === 0 ? (
          <div className="card empty-state" style={{ marginTop: '1rem' }}>
            <h3>No live matches right now</h3>
            <p>When a tournament is in play, scores appear here in real time.</p>
            <div className="form-actions" style={{ marginTop: '0.75rem' }}>
              <Link to="/matches" className="btn btn-primary btn-sm">
                Browse all matches
              </Link>
              {isAuthenticated && (
                <Link to="/admin/create-org" className="btn btn-secondary btn-sm">
                  Create a tournament
                </Link>
              )}
            </div>
          </div>
        ) : (
          <div className="match-scroll-row" style={{ marginTop: '1rem' }}>
            {visibleLive.map((m) => (
              <MatchCard key={m.id} match={m} className="match-card-scroll" />
            ))}
          </div>
        )}
      </section>
    </>
  );
}
