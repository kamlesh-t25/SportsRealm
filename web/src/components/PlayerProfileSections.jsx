import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ROLE_CATEGORIES,
  roleOptions,
} from '../utils/playerRoles';
import PageLoader from './PageLoader';

function formatOvers(balls) {
  if (!balls) return '—';
  return `${Math.floor(balls / 6)}.${balls % 6}`;
}

function formatStat(value) {
  if (value == null || value === '') return '—';
  return value;
}

function formatDate(iso) {
  if (!iso) return '—';
  try {
    return new Date(iso).toLocaleDateString(undefined, {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
    });
  } catch {
    return '—';
  }
}

function fieldingTotal(row) {
  return (row.catches || 0) + (row.stumpings || 0) + (row.runOuts || 0);
}

export function StatCard({ label, value, hint, accent }) {
  return (
    <div className={`stat-card${accent ? ` stat-card--${accent}` : ''}`}>
      <span className="stat-card-label">{label}</span>
      <strong className="stat-card-value">{formatStat(value)}</strong>
      {hint ? <span className="stat-card-hint">{hint}</span> : null}
    </div>
  );
}

function StatsSection({ title, subtitle, children, tone }) {
  return (
    <section className={`player-stats-section player-stats-section--${tone || 'default'}`}>
      <header className="player-stats-section-header">
        <h3>{title}</h3>
        {subtitle ? <p>{subtitle}</p> : null}
      </header>
      <div className="stats-grid">{children}</div>
    </section>
  );
}

function StatsGridBody({ s }) {
  const winPct =
    s.matchesPlayed > 0
      ? Math.round((s.matchesWon / s.matchesPlayed) * 100)
      : null;

  return (
    <>
      <StatsSection title="Match record" subtitle="Playing XI appearances only" tone="record">
        <StatCard label="Matches" value={s.matchesPlayed} accent="primary" />
        <StatCard label="Won" value={s.matchesWon} accent="win" />
        <StatCard label="Lost" value={s.matchesLost} accent="loss" />
        <StatCard label="Tied" value={s.matchesTied} accent="tie" />
        <StatCard
          label="Win %"
          value={winPct != null ? `${winPct}%` : '—'}
          hint="Of matches played"
        />
        <StatCard label="POTM awards" value={s.awards || 0} hint="Player of the match" />
      </StatsSection>

      <StatsSection title="Batting" tone="batting">
        <StatCard label="Runs" value={s.runs} accent="primary" />
        <StatCard label="Highest" value={s.highestScore} />
        <StatCard label="Average" value={s.battingAverage ?? '—'} />
        <StatCard label="Strike rate" value={s.strikeRate ?? '—'} />
        <StatCard label="Balls faced" value={s.ballsFaced} />
        <StatCard label="Fours" value={s.fours} />
        <StatCard label="Sixes" value={s.sixes} />
        <StatCard label="Dismissals" value={s.dismissals} />
      </StatsSection>

      <StatsSection title="Bowling" tone="bowling">
        <StatCard label="Wickets" value={s.wickets} accent="primary" />
        <StatCard label="Best figures" value={s.bestBowling} />
        <StatCard label="Economy" value={s.economy ?? '—'} />
        <StatCard label="Average" value={s.bowlingAverage ?? '—'} />
        <StatCard label="Overs" value={formatOvers(s.ballsBowled)} />
        <StatCard label="Runs conceded" value={s.runsConceded} />
      </StatsSection>

      <StatsSection title="Fielding" subtitle="Dismissals credited in the field" tone="fielding">
        <StatCard label="Catches" value={s.catches || 0} accent="primary" />
        <StatCard label="Stumpings" value={s.stumpings || 0} />
        <StatCard label="Run outs" value={s.runOuts || 0} />
        <StatCard
          label="Total dismissals"
          value={(s.catches || 0) + (s.stumpings || 0) + (s.runOuts || 0)}
        />
      </StatsSection>

      {(s.matchesAsCaptain > 0 || s.tossesWonAsCaptain > 0 || s.matchesWonAsCaptain > 0) ? (
        <StatsSection title="Captaincy" tone="captain">
          <StatCard label="Matches as captain" value={s.matchesAsCaptain} accent="primary" />
          <StatCard label="Tosses won" value={s.tossesWonAsCaptain} />
          <StatCard label="Matches won" value={s.matchesWonAsCaptain} />
          <StatCard
            label="Captain win %"
            value={
              s.matchesAsCaptain > 0
                ? `${Math.round((s.matchesWonAsCaptain / s.matchesAsCaptain) * 100)}%`
                : '—'
            }
          />
        </StatsSection>
      ) : null}
    </>
  );
}

export function PlayerStatsGrid({ stats, statsByBallType }) {
  const hasBallTypeTabs = Array.isArray(statsByBallType) && statsByBallType.length > 0;
  const [selectedTab, setSelectedTab] = useState('all');

  const activeStats =
    hasBallTypeTabs && selectedTab !== 'all'
      ? statsByBallType.find((bt) => bt.ballType === selectedTab) || stats || {}
      : stats || {};

  function capitalizeLabel(str) {
    if (!str) return str;
    return str.charAt(0).toUpperCase() + str.slice(1).toLowerCase();
  }

  return (
    <div className="player-career-stats">
      {hasBallTypeTabs && (
        <div className="player-stats-ball-type-tabs">
          <button
            type="button"
            className={`player-stats-tab${selectedTab === 'all' ? ' player-stats-tab--active' : ''}`}
            onClick={() => setSelectedTab('all')}
          >
            All
          </button>
          {statsByBallType.map((bt) => (
            <button
              key={bt.ballType}
              type="button"
              className={`player-stats-tab${selectedTab === bt.ballType ? ' player-stats-tab--active' : ''}`}
              onClick={() => setSelectedTab(bt.ballType)}
            >
              {capitalizeLabel(bt.ballType)}
            </button>
          ))}
        </div>
      )}
      <StatsGridBody s={activeStats} />
    </div>
  );
}

const PAGE_SIZE = 5;

export function usePaginatedProfileData(fetchPage, active) {
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(true);
  const [loading, setLoading] = useState(false);
  const [failed, setFailed] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);
  const loadingRef = useRef(false);

  const reset = useCallback(() => {
    setItems([]);
    setPage(0);
    setHasMore(true);
    setFailed(false);
  }, []);

  useEffect(() => {
    if (!active) return;
    reset();
  }, [active, fetchPage, reset]);

  useEffect(() => {
    if (!active || loadingRef.current) return;
    if (page > 0 && !hasMore) return;

    let cancelled = false;
    loadingRef.current = true;
    setLoading(true);

    fetchPage(page, PAGE_SIZE)
      .then((res) => {
        if (cancelled) return;
        setItems((prev) => (page === 0 ? res.items : [...prev, ...res.items]));
        setHasMore(page + 1 < res.totalPages);
        setFailed(false);
      })
      .catch(() => {
        if (!cancelled) setFailed(true);
      })
      .finally(() => {
        loadingRef.current = false;
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [active, page, fetchPage, reloadKey]);

  const loadMore = useCallback(() => {
    if (loadingRef.current || !hasMore) return;
    setPage((p) => p + 1);
  }, [hasMore]);

  const retry = useCallback(() => {
    setFailed(false);
    if (page === 0 && items.length === 0) {
      setReloadKey((k) => k + 1);
      return;
    }
    setReloadKey((k) => k + 1);
  }, [page, items.length]);

  return { items, loading, failed, hasMore, loadMore, retry, page };
}

export function ProfileScrollSentinel({ onVisible, disabled }) {
  const ref = useRef(null);

  useEffect(() => {
    const el = ref.current;
    if (!el || disabled) return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) {
          onVisible?.();
        }
      },
      { rootMargin: '120px' }
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [onVisible, disabled]);

  return <div ref={ref} className="profile-scroll-sentinel" aria-hidden="true" />;
}

export function PlayerAwardsList({ awards, loading, failed, hasMore, loadMore, retry }) {
  if (failed && awards.length === 0) {
    return (
      <div className="player-panel">
        <h3>Player of the match awards</h3>
        <p className="list-empty">Could not load awards.</p>
        <button type="button" className="btn btn-secondary btn-sm" onClick={retry}>
          Retry
        </button>
      </div>
    );
  }

  return (
    <div className="player-panel">
      <h3>Player of the match awards</h3>
      {awards.length === 0 && !loading ? (
        <p className="list-empty">No awards yet.</p>
      ) : (
        <ul className="profile-awards-list">
          {awards.map((row) => (
            <li key={row.matchId} className="profile-award-row">
              <div className="profile-award-main">
                <strong>{row.tournamentName}</strong>
                <Link to={`/matches/${row.matchId}`} className="profile-inline-link">
                  {row.matchLabel}
                </Link>
                <span className="profile-award-result">{row.resultText}</span>
              </div>
              <div className="profile-award-side">
                <span className="profile-award-date">{formatDate(row.awardedAt)}</span>
                <Link to={`/matches/${row.matchId}`} className="btn btn-secondary btn-sm profile-row-action">
                  Match details
                </Link>
              </div>
            </li>
          ))}
        </ul>
      )}
      {loading ? <PageLoader message="Loading awards" variant="compact" className="profile-section-loading" /> : null}
      {failed && awards.length > 0 ? (
        <button type="button" className="btn btn-secondary btn-sm" onClick={retry}>
          Retry loading more
        </button>
      ) : null}
      <ProfileScrollSentinel onVisible={loadMore} disabled={!hasMore || loading || failed} />
    </div>
  );
}

export function PlayerTournamentStatsList({
  rows,
  loading,
  failed,
  hasMore,
  loadMore,
  retry,
}) {
  if (failed && rows.length === 0) {
    return (
      <div className="player-panel">
        <h3>Tournament stats</h3>
        <p className="list-empty">Could not load tournament stats.</p>
        <button type="button" className="btn btn-secondary btn-sm" onClick={retry}>
          Retry
        </button>
      </div>
    );
  }

  return (
    <div className="player-panel">
      <h3>Tournament stats</h3>
      {rows.length === 0 && !loading ? (
        <p className="list-empty">No tournament stats yet.</p>
      ) : (
        <div className="table-wrap player-table-wrap">
          <table className="player-data-table">
            <thead>
              <tr>
                <th>Tournament</th>
                <th>M</th>
                <th>Runs</th>
                <th>Wkts</th>
                <th>4s</th>
                <th>6s</th>
                <th>Ct</th>
                <th>St</th>
                <th>RO</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.tournamentId}>
                  <td>
                    {row.tournamentSlug ? (
                      <Link to={`/tournaments/${row.tournamentSlug}`} className="profile-inline-link">
                        {row.tournamentName}
                      </Link>
                    ) : (
                      row.tournamentName
                    )}
                  </td>
                  <td>{row.matchesPlayed}</td>
                  <td>{row.runs}</td>
                  <td>{row.wickets}</td>
                  <td>{row.fours}</td>
                  <td>{row.sixes}</td>
                  <td>{row.catches || 0}</td>
                  <td>{row.stumpings || 0}</td>
                  <td>{row.runOuts || 0}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {loading ? <PageLoader message="Loading tournaments" variant="compact" className="profile-section-loading" /> : null}
      {failed && rows.length > 0 ? (
        <button type="button" className="btn btn-secondary btn-sm" onClick={retry}>
          Retry loading more
        </button>
      ) : null}
      <ProfileScrollSentinel onVisible={loadMore} disabled={!hasMore || loading || failed} />
    </div>
  );
}

function RecentFormStat({ label, value, muted }) {
  if (value == null || value === '' || value === '—' || value === 0) {
    if (muted) return null;
  }
  return (
    <span className="recent-form-stat">
      <span className="recent-form-stat-label">{label}</span>
      <strong>{value}</strong>
    </span>
  );
}

function RecentFormCard({ row }) {
  const batted = row.ballsFaced > 0 || row.runs > 0 || row.dismissal;
  const bowled = row.ballsBowled > 0 || row.wickets > 0;
  const fielded = fieldingTotal(row) > 0;

  return (
    <article className="recent-form-card">
      <header className="recent-form-card-header">
        <div>
          <Link to={`/matches/${row.matchId}`} className="recent-form-match-link">
            {row.label}
          </Link>
          <p className="recent-form-tournament">{row.tournamentName}</p>
        </div>
        <div className="recent-form-card-meta">
          <span className="recent-form-date">{formatDate(row.playedAt)}</span>
          {row.resultText ? <span className="recent-form-result">{row.resultText}</span> : null}
        </div>
      </header>

      <div className="recent-form-card-body">
        {batted ? (
          <div className="recent-form-block">
            <span className="recent-form-block-title">Batting</span>
            <div className="recent-form-stats">
              <RecentFormStat label="Runs" value={row.runs} />
              <RecentFormStat label="Balls faced" value={row.ballsFaced || '—'} />
              {row.dismissal ? (
                <RecentFormStat label="Dismissal" value={row.dismissal} />
              ) : null}
            </div>
          </div>
        ) : null}

        {bowled ? (
          <div className="recent-form-block">
            <span className="recent-form-block-title">Bowling</span>
            <div className="recent-form-stats">
              <RecentFormStat label="Overs" value={formatOvers(row.ballsBowled)} />
              <RecentFormStat label="Wickets" value={row.wickets || '—'} />
            </div>
          </div>
        ) : null}

        {fielded ? (
          <div className="recent-form-block">
            <span className="recent-form-block-title">Fielding</span>
            <div className="recent-form-stats">
              <RecentFormStat label="Catches" value={row.catches || 0} muted />
              <RecentFormStat label="Run outs" value={row.runOuts || 0} muted />
              <RecentFormStat label="Stumpings" value={row.stumpings || 0} muted />
            </div>
          </div>
        ) : null}

        {!batted && !bowled && !fielded ? (
          <p className="recent-form-idle">In playing XI — no individual scoring contribution recorded.</p>
        ) : null}
      </div>

      <footer className="recent-form-card-footer">
        <Link to={`/matches/${row.matchId}`} className="btn btn-secondary btn-sm profile-row-action">
          View match
        </Link>
      </footer>
    </article>
  );
}

export function PlayerRecentFormSection({ rows, loading, failed, onRetry }) {
  if (loading && rows.length === 0) {
    return (
      <div className="player-panel">
        <h3>Recent form</h3>
        <PageLoader message="Loading recent form" variant="compact" className="profile-section-loading" />
      </div>
    );
  }

  if (failed && rows.length === 0) {
    return (
      <div className="player-panel">
        <h3>Recent form</h3>
        <p className="list-empty">Could not load recent form.</p>
        <button type="button" className="btn btn-secondary btn-sm" onClick={onRetry}>
          Retry
        </button>
      </div>
    );
  }

  return (
    <div className="player-panel">
      <header className="player-panel-header">
        <div>
          <h3>Recent form</h3>
          <p className="player-panel-subtitle">Last 5 matches with batting, bowling and fielding breakdown</p>
        </div>
      </header>
      {rows.length === 0 ? (
        <p className="list-empty">No scored matches yet.</p>
      ) : (
        <div className="recent-form-list">
          {rows.map((row) => (
            <RecentFormCard key={`${row.matchId}-${row.playedAt}`} row={row} />
          ))}
        </div>
      )}
    </div>
  );
}

export function PlayerRoleForm({ roleForm, setRoleForm, catalog, onSubmit, saving, onCancel }) {
  const primary = roleOptions(catalog, ROLE_CATEGORIES.PRIMARY);
  const batting = roleOptions(catalog, ROLE_CATEGORIES.BATTING);
  const bowling = roleOptions(catalog, ROLE_CATEGORIES.BOWLING);

  return (
    <form onSubmit={onSubmit}>
      <div className="form-row">
        <div className="field">
          <label>Primary role</label>
          <select
            value={roleForm.primaryRole}
            onChange={(e) => setRoleForm({ ...roleForm, primaryRole: e.target.value })}
          >
            {primary.map((r) => (
              <option key={r.code || 'none'} value={r.code}>
                {r.label}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label>Batting hand</label>
          <select
            value={roleForm.battingHand}
            onChange={(e) => setRoleForm({ ...roleForm, battingHand: e.target.value })}
          >
            {batting.map((r) => (
              <option key={r.code || 'none'} value={r.code}>
                {r.label}
              </option>
            ))}
          </select>
        </div>
      </div>
      <div className="field">
        <label>Bowling style</label>
        <select
          value={roleForm.bowlingStyle}
          onChange={(e) => setRoleForm({ ...roleForm, bowlingStyle: e.target.value })}
        >
          {bowling.map((r) => (
            <option key={r.code || 'none'} value={r.code}>
              {r.label}
            </option>
          ))}
        </select>
      </div>
      <div className="form-actions">
        {onCancel ? (
          <button type="button" className="btn btn-secondary" onClick={onCancel}>
            Cancel
          </button>
        ) : null}
        <button type="submit" className="btn btn-primary" disabled={saving}>
          {saving ? 'Saving…' : 'Save playing profile'}
        </button>
      </div>
    </form>
  );
}
