import { useEffect, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import MatchCard from '../components/MatchCard';
import Pagination, { paginateItems } from '../components/Pagination';
import { useAuth } from '../context/AuthContext';
import PageLoader from '../components/PageLoader';

const PERIODS = [
  { id: 'all', label: 'All' },
  { id: 'live', label: 'Live' },
  { id: 'upcoming', label: 'Upcoming' },
  { id: 'completed', label: 'Completed' },
];

const PAGE_SIZE = 12;

export default function Matches() {
  const { isAuthenticated, user } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const period = searchParams.get('period') || 'all';
  const tournamentFilter = searchParams.get('tournament') || '';
  const dateFrom = searchParams.get('from') || '';
  const dateTo = searchParams.get('to') || '';
  const mineOnly = searchParams.get('mine') === '1';
  const [matches, setMatches] = useState([]);
  const [globalLiveCount, setGlobalLiveCount] = useState(0);
  const [scorerMatchIds, setScorerMatchIds] = useState(new Set());
  const [tournaments, setTournaments] = useState([]);
  const [tournamentSearch, setTournamentSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [page, setPage] = useState(0);

  useEffect(() => {
    api.publicTournaments().then(setTournaments).catch(() => setTournaments([]));
  }, []);

  useEffect(() => {
    const pollMs = 5000;
    const loadLiveCount = () =>
      api
        .publicMatches({
          period: 'live',
          tournamentId: tournamentFilter || undefined,
        })
        .then((rows) => setGlobalLiveCount(rows.length))
        .catch(() => setGlobalLiveCount(0));
    loadLiveCount();
    const id = setInterval(loadLiveCount, pollMs);
    return () => clearInterval(id);
  }, [tournamentFilter]);

  useEffect(() => {
    if (!isAuthenticated) {
      setScorerMatchIds(new Set());
      return undefined;
    }
    let cancelled = false;
    api
      .myMatches()
      .then((rows) => {
        if (cancelled) return;
        const ids = new Set(
          rows
            .filter((m) => m.scorers?.some((s) => Number(s.userId) === Number(user?.id)))
            .map((m) => m.id)
        );
        setScorerMatchIds(ids);
      })
      .catch(() => {
        if (!cancelled) setScorerMatchIds(new Set());
      });
    return () => {
      cancelled = true;
    };
  }, [isAuthenticated, user?.id]);

  useEffect(() => {
    setPage(0);
  }, [period, tournamentFilter, mineOnly, dateFrom, dateTo]);

  useEffect(() => {
    setLoading(true);
    const params = {
      period: tournamentFilter ? 'all' : period,
      tournamentId: tournamentFilter || undefined,
      mine: mineOnly && isAuthenticated,
    };
    const pollMs = period === 'live' ? 5000 : 0;
    const load = () =>
      api
        .publicMatches(params)
        .then(setMatches)
        .catch(() => setMatches([]))
        .finally(() => setLoading(false));
    load();
    if (!pollMs) return undefined;
    const id = setInterval(load, pollMs);
    return () => clearInterval(id);
  }, [period, tournamentFilter, mineOnly, isAuthenticated]);

  const filteredTournaments = useMemo(() => {
    if (!tournamentSearch.trim()) return tournaments;
    const q = tournamentSearch.trim().toLowerCase();
    return tournaments.filter((t) => t.name.toLowerCase().includes(q));
  }, [tournaments, tournamentSearch]);

  const visibleMatches = useMemo(() => {
    if (!dateFrom && !dateTo) return matches;
    return matches.filter((m) => {
      if (!m.scheduledAt) return false;
      const d = m.scheduledAt.slice(0, 10);
      if (dateFrom && d < dateFrom) return false;
      if (dateTo && d > dateTo) return false;
      return true;
    });
  }, [matches, dateFrom, dateTo]);

  const paged = useMemo(
    () => paginateItems(visibleMatches, page, PAGE_SIZE),
    [visibleMatches, page],
  );

  function setTournamentFilter(next) {
    const nextParams = new URLSearchParams(searchParams);
    if (next) nextParams.set('tournament', next);
    else nextParams.delete('tournament');
    setSearchParams(nextParams, { replace: true });
  }

  function setDateFrom(val) {
    const nextParams = new URLSearchParams(searchParams);
    if (val) nextParams.set('from', val);
    else nextParams.delete('from');
    setSearchParams(nextParams, { replace: true });
  }

  function setDateTo(val) {
    const nextParams = new URLSearchParams(searchParams);
    if (val) nextParams.set('to', val);
    else nextParams.delete('to');
    setSearchParams(nextParams, { replace: true });
  }

  function setPeriod(next) {
    const nextParams = new URLSearchParams(searchParams);
    if (next === 'all') nextParams.delete('period');
    else nextParams.set('period', next);
    setSearchParams(nextParams, { replace: true });
  }

  function toggleMineOnly(checked) {
    const nextParams = new URLSearchParams(searchParams);
    if (checked) nextParams.set('mine', '1');
    else nextParams.delete('mine');
    setSearchParams(nextParams, { replace: true });
  }

  return (
    <>
      <div className="page-header">
        <div>
          <h1 style={{ marginBottom: '0.25rem' }}>Matches</h1>
          <p style={{ margin: 0, color: 'var(--text-muted)' }}>
            Live scores, upcoming fixtures, and recent results
          </p>
        </div>
        {period === 'live' && (
          <span className="badge badge-live" style={{ alignSelf: 'flex-start' }}>
            Auto-refresh
          </span>
        )}
        {isAuthenticated && (
          <Link to="/matches/start" className="btn btn-primary btn-sm" style={{ alignSelf: 'flex-start' }}>
            Start a match
          </Link>
        )}
      </div>

      <div className="match-period-tabs">
        {PERIODS.map((p) => (
          <button
            key={p.id}
            type="button"
            className={period === p.id ? 'active' : ''}
            onClick={() => setPeriod(p.id)}
          >
            {p.label}
            {p.id === 'live' && globalLiveCount > 0 && period !== 'live' ? ` (${globalLiveCount})` : ''}
          </button>
        ))}
      </div>
      {tournamentFilter && period !== 'all' && (
        <p className="field-hint" style={{ marginBottom: 0 }}>
          Period filter is disabled while a tournament is selected — showing all matches for this tournament.
        </p>
      )}

      <div className={`card filter-bar matches-filters${mineOnly ? ' matches-filters-active' : ''}`}>
        <div className="field" style={{ margin: 0, minWidth: '200px' }}>
          <label htmlFor="matches-tournament-search">Tournament</label>
          <input
            id="matches-tournament-search"
            type="search"
            placeholder="Search tournament name…"
            value={tournamentSearch}
            onChange={(e) => setTournamentSearch(e.target.value)}
            style={{ marginBottom: '0.3rem' }}
          />
          <select
            id="matches-tournament"
            value={tournamentFilter}
            onChange={(e) => setTournamentFilter(e.target.value)}
          >
            <option value="">All tournaments</option>
            {filteredTournaments.map((t) => (
              <option key={t.id} value={t.id}>
                {t.name}
              </option>
            ))}
          </select>
        </div>
        <div className="field" style={{ margin: 0 }}>
          <label>Date range</label>
          <div style={{ display: 'flex', gap: '0.4rem', alignItems: 'center' }}>
            <input
              type="date"
              value={dateFrom}
              onChange={(e) => setDateFrom(e.target.value)}
              style={{ flex: 1, minWidth: '130px' }}
              aria-label="From date"
            />
            <span style={{ color: 'var(--text-muted)', fontSize: '0.8rem' }}>to</span>
            <input
              type="date"
              value={dateTo}
              onChange={(e) => setDateTo(e.target.value)}
              style={{ flex: 1, minWidth: '130px' }}
              aria-label="To date"
            />
            {(dateFrom || dateTo) && (
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => {
                  const nextParams = new URLSearchParams(searchParams);
                  nextParams.delete('from');
                  nextParams.delete('to');
                  setSearchParams(nextParams, { replace: true });
                }}
                style={{ whiteSpace: 'nowrap' }}
              >
                Clear
              </button>
            )}
          </div>
        </div>
        {isAuthenticated ? (
          <label className={`filter-check filter-check-mine${mineOnly ? ' filter-check-mine-active' : ''}`}>
            <input
              type="checkbox"
              checked={mineOnly}
              onChange={(e) => toggleMineOnly(e.target.checked)}
            />
            <span>
              <strong>My matches only</strong>
              <span className="filter-check-hint">
                {mineOnly ? 'Showing matches you score or play in' : 'Filter to your assigned matches'}
              </span>
            </span>
          </label>
        ) : (
          <p className="matches-login-hint">
            <Link to="/login" style={{ color: 'var(--accent)' }}>
              Log in
            </Link>{' '}
            to filter matches assigned to you.
          </p>
        )}
      </div>

      {loading && matches.length === 0 ? (
        <PageLoader message="Loading matches" variant="inline" />
      ) : matches.length === 0 ? (
        <div className="card empty-state">
          <h3>No matches found</h3>
          <p>Try a different filter or check back when tournaments are in play.</p>
          <Link to="/" className="btn btn-secondary btn-sm" style={{ marginTop: '0.75rem' }}>
            Back to home
          </Link>
        </div>
      ) : visibleMatches.length === 0 ? (
        <div className="card empty-state">
          <h3>No matches in this date range</h3>
          <p>No matches are scheduled between those dates. Try widening the date range or clearing the filter.</p>
        </div>
      ) : (
        <>
          <div className="match-list-grid">
            {paged.items.map((m) => (
              <MatchCard key={m.id} match={m} canScore={scorerMatchIds.has(m.id)} />
            ))}
          </div>
          <Pagination
            page={paged.page}
            totalPages={paged.totalPages}
            total={paged.total}
            onPageChange={setPage}
          />
        </>
      )}
    </>
  );
}
