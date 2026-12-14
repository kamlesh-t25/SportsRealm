import { useEffect, useMemo, useState } from 'react';
import { useParams } from 'react-router-dom';
import MatchCard from '../components/MatchCard';
import Pagination, { paginateItems } from '../components/Pagination';
import { api } from '../api/client';
import { useApiToast } from '../hooks/useApiToast';
import PageLoader from '../components/PageLoader';

const MATCH_PAGE_SIZE = 12;

const PERIODS = [
  { id: 'all', label: 'All' },
  { id: 'live', label: 'Live' },
  { id: 'upcoming', label: 'Upcoming' },
  { id: 'completed', label: 'Completed' },
];

function formatLabel(overs) {
  if (overs === 20) return 'T20';
  if (overs === 50) return 'ODI';
  if (overs === 10) return 'T10';
  return `${overs} overs`;
}

function isLive(status) {
  return (
    status === 'LIVE' ||
    status === 'INNINGS_BREAK' ||
    status === 'SUPER_OVER_BREAK' ||
    status === 'RESULT_PENDING'
  );
}

function StandingsTable({ rows }) {
  if (!rows?.length) {
    return <p className="list-empty">No results yet.</p>;
  }
  return (
    <div className="table-wrap">
      <table>
        <thead>
          <tr>
            <th>#</th>
            <th>Team</th>
            <th>P</th>
            <th>W</th>
            <th>L</th>
            <th>Pts</th>
            <th>NRR</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.teamId}>
              <td>{row.position}</td>
              <td>{row.teamName}</td>
              <td>{row.played}</td>
              <td>{row.won}</td>
              <td>{row.lost}</td>
              <td>{row.points}</td>
              <td>{row.nrr != null ? Number(row.nrr).toFixed(3) : '—'}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function LeaderboardTable({ rows, type }) {
  if (!rows?.length) {
    return <p className="list-empty">No stats yet.</p>;
  }
  return (
    <div className="table-wrap">
      <table>
        <thead>
          <tr>
            <th>#</th>
            <th>Player</th>
            {type === 'batting' ? (
              <>
                <th>Runs</th>
                <th>Balls</th>
              </>
            ) : (
              <th>Wkts</th>
            )}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.playerId}>
              <td>{row.position}</td>
              <td>{row.playerName}</td>
              {type === 'batting' ? (
                <>
                  <td>{row.runs}</td>
                  <td>{row.balls}</td>
                </>
              ) : (
                <td>{row.wickets}</td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export default function TournamentPublic() {
  const { slug } = useParams();
  const { error: toastError } = useApiToast();
  const [tournament, setTournament] = useState(null);
  const [tab, setTab] = useState('matches');
  const [matchPeriod, setMatchPeriod] = useState('all');
  const [matches, setMatches] = useState([]);
  const [standings, setStandings] = useState([]);
  const [groupStandings, setGroupStandings] = useState([]);
  const [battingLeaders, setBattingLeaders] = useState([]);
  const [bowlingLeaders, setBowlingLeaders] = useState([]);
  const [standingsView, setStandingsView] = useState('overall');
  const [loadFailed, setLoadFailed] = useState(false);
  const [matchPage, setMatchPage] = useState(0);

  useEffect(() => {
    Promise.allSettled([
      api.publicTournament(slug),
      api.publicTournamentMatchSummaries(slug),
      api.publicStandings(slug),
      api.publicGroupedStandings(slug),
      api.publicBattingLeaderboard(slug),
      api.publicBowlingLeaderboard(slug),
    ])
      .then(([t, m, s, gs, bat, bowl]) => {
        if (t.status === 'rejected') { setLoadFailed(true); toastError(t.reason); return; }
        setTournament(t.value);
        setLoadFailed(false);
        if (m.status === 'fulfilled') setMatches(m.value);
        if (s.status === 'fulfilled') setStandings(s.value);
        if (gs.status === 'fulfilled') {
          setGroupStandings(gs.value);
          if (gs.value.length > 1 || (gs.value[0] && gs.value[0].groupName !== 'Overall')) {
            setStandingsView(gs.value[0]?.groupName || 'overall');
          }
        }
        if (bat.status === 'fulfilled') setBattingLeaders(bat.value);
        if (bowl.status === 'fulfilled') setBowlingLeaders(bowl.value);
      });
  }, [slug]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (matchPeriod !== 'live') return undefined;
    const id = setInterval(() => {
      api.publicTournamentMatchSummaries(slug).then(setMatches).catch(() => {});
    }, 5000);
    return () => clearInterval(id);
  }, [slug, matchPeriod]);

  const visibleMatches = useMemo(() => {
    switch (matchPeriod) {
      case 'live':
        return matches.filter((m) => isLive(m.status));
      case 'upcoming':
        return matches.filter((m) => m.status === 'SCHEDULED');
      case 'completed':
        return matches.filter((m) => m.status === 'COMPLETED');
      default:
        return matches;
    }
  }, [matches, matchPeriod]);

  useEffect(() => {
    setMatchPage(0);
  }, [matchPeriod]);

  const pagedMatches = useMemo(
    () => paginateItems(visibleMatches, matchPage, MATCH_PAGE_SIZE),
    [visibleMatches, matchPage],
  );

  const activeGroupRows = useMemo(() => {
    if (standingsView === 'overall') return standings;
    const g = groupStandings.find((x) => x.groupName === standingsView);
    return g?.standings || [];
  }, [standingsView, standings, groupStandings]);

  const hasMultipleGroups = groupStandings.length > 1;

  if (loadFailed && !tournament) {
    return (
      <div className="card" style={{ textAlign: 'center' }}>
        <p className="list-empty">Could not load tournament.</p>
        <button
          type="button"
          className="btn btn-secondary"
          onClick={() => window.location.reload()}
        >
          Try again
        </button>
      </div>
    );
  }
  if (!tournament) return <PageLoader />;

  return (
    <>
      <div className="hero">
        <span className="badge badge-upcoming">{tournament.status}</span>
        {tournament.status === 'DRAFT' && (
          <p className="field-hint" style={{ marginTop: '0.5rem' }}>
            Preview — this tournament is not published yet. Only org members can see this page.
          </p>
        )}
        <h1>{tournament.name}</h1>
        <p>
          {formatLabel(tournament.oversPerInnings)}
          {tournament.venue ? ` · ${tournament.venue}` : ''}
        </p>
      </div>

      <div className="tabs">
        <button type="button" className={tab === 'matches' ? 'active' : ''} onClick={() => setTab('matches')}>
          Matches
        </button>
        <button type="button" className={tab === 'standings' ? 'active' : ''} onClick={() => setTab('standings')}>
          Points table
        </button>
        <button type="button" className={tab === 'leaderboards' ? 'active' : ''} onClick={() => setTab('leaderboards')}>
          Leaderboards
        </button>
      </div>

      {tab === 'matches' && (
        <>
          <div className="match-period-tabs" style={{ marginTop: '0.75rem' }}>
            {PERIODS.map((p) => (
              <button
                key={p.id}
                type="button"
                className={matchPeriod === p.id ? 'active' : ''}
                onClick={() => setMatchPeriod(p.id)}
              >
                {p.label}
              </button>
            ))}
          </div>

          {visibleMatches.length === 0 ? (
            <div className="card empty-state" style={{ marginTop: '1rem' }}>
              <h3>No {matchPeriod === 'all' ? '' : `${matchPeriod} `}matches</h3>
              <p>
                {matchPeriod === 'live'
                  ? 'No live matches right now.'
                  : matchPeriod === 'completed'
                    ? 'No completed matches yet.'
                    : matchPeriod === 'upcoming'
                      ? 'No upcoming matches scheduled.'
                      : 'Fixtures will appear here once they are scheduled for this tournament.'}
              </p>
            </div>
          ) : (
            <>
              <div className="match-list-grid" style={{ marginTop: '1rem' }}>
                {pagedMatches.items.map((m) => (
                  <MatchCard key={m.id} match={m} />
                ))}
              </div>
              <Pagination
                page={pagedMatches.page}
                totalPages={pagedMatches.totalPages}
                total={pagedMatches.total}
                onPageChange={setMatchPage}
              />
            </>
          )}
        </>
      )}

      {tab === 'standings' && (
        <div className="card" style={{ marginTop: '1rem' }}>
          {hasMultipleGroups && (
            <div className="match-period-tabs" style={{ marginBottom: '1rem' }}>
              <button
                type="button"
                className={standingsView === 'overall' ? 'active' : ''}
                onClick={() => setStandingsView('overall')}
              >
                Overall
              </button>
              {groupStandings.map((g) => (
                <button
                  key={g.groupName}
                  type="button"
                  className={standingsView === g.groupName ? 'active' : ''}
                  onClick={() => setStandingsView(g.groupName)}
                >
                  {g.groupName}
                </button>
              ))}
            </div>
          )}
          <StandingsTable rows={activeGroupRows} />
        </div>
      )}

      {tab === 'leaderboards' && (
        <div className="grid grid-2" style={{ marginTop: '1rem' }}>
          <div className="card">
            <h3 style={{ marginTop: 0 }}>Top run scorers</h3>
            <LeaderboardTable rows={battingLeaders} type="batting" />
          </div>
          <div className="card">
            <h3 style={{ marginTop: 0 }}>Top wicket takers</h3>
            <LeaderboardTable rows={bowlingLeaders} type="bowling" />
          </div>
        </div>
      )}
    </>
  );
}
