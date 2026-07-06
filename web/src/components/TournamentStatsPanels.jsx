import { useMemo, useState } from 'react';

function StandingsTable({ rows, emptyHint }) {
  if (!rows?.length) {
    return <p className="list-empty">{emptyHint || 'No standings yet.'}</p>;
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
              <td>{row.nrr}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function KnockoutResultsTable({ matches }) {
  if (!matches.length) {
    return <p className="list-empty">No knockout matches yet.</p>;
  }
  return (
    <div className="table-wrap">
      <table>
        <thead>
          <tr>
            <th>Round</th>
            <th>Match</th>
            <th>Status</th>
            <th>Result</th>
          </tr>
        </thead>
        <tbody>
          {matches.map((m) => (
            <tr key={m.id}>
              <td>{m.round}{m.groupName ? ` · Group ${m.groupName}` : ''}</td>
              <td>
                {m.homeTeamName} vs {m.awayTeamName}
              </td>
              <td>{m.status}</td>
              <td>
                {m.status === 'COMPLETED' ? 'Completed' : m.status === 'LIVE' ? 'In progress' : '—'}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function isKnockoutRound(round) {
  const r = (round || '').toLowerCase();
  return (
    r.includes('final') ||
    r.includes('semi') ||
    r.includes('quarter') ||
    r.includes('round of') ||
    r.includes('playoff') ||
    r.includes('knockout')
  );
}

function isFinalRound(round) {
  const r = (round || '').toLowerCase();
  return r.includes('final') && !r.includes('semi');
}

export function TournamentStandingsPanel({
  standings,
  groupStandings,
  matches,
  registeredTeamCount = 0,
  fixtureFormat,
}) {
  const hasGroups =
    groupStandings.length > 1 ||
    (fixtureFormat && (fixtureFormat.includes('GROUP') || fixtureFormat === 'GROUP_ROUND_ROBIN'));
  const knockoutMatches = useMemo(
    () =>
      [...(matches || [])]
        .filter((m) => isKnockoutRound(m.round) && !isFinalRound(m.round))
        .sort((a, b) => a.matchNumber - b.matchNumber),
    [matches],
  );
  const finalMatches = useMemo(
    () =>
      [...(matches || [])]
        .filter((m) => isFinalRound(m.round))
        .sort((a, b) => a.matchNumber - b.matchNumber),
    [matches],
  );
  const showKnockoutStage = knockoutMatches.length > 0 || finalMatches.length > 0;

  const [stage, setStage] = useState('league');
  const [groupView, setGroupView] = useState('overall');

  const leagueRows = useMemo(() => {
    if (!hasGroups || groupView === 'overall') return standings;
    const g = groupStandings.find((x) => x.groupName === groupView);
    return g?.standings || [];
  }, [hasGroups, groupView, standings, groupStandings]);

  const emptyHint =
    registeredTeamCount === 0
      ? 'Register teams to populate the points table.'
      : 'Standings will update as matches are completed.';

  return (
    <div className="card" style={{ marginTop: '1rem' }}>
      <h3 style={{ marginTop: 0 }}>Standings</h3>
      {showKnockoutStage && (
        <div className="match-period-tabs" style={{ marginBottom: '1rem' }}>
          <button type="button" className={stage === 'league' ? 'active' : ''} onClick={() => setStage('league')}>
            League / group stage
          </button>
          <button
            type="button"
            className={stage === 'knockout' ? 'active' : ''}
            onClick={() => setStage('knockout')}
          >
            Knockout
          </button>
          <button type="button" className={stage === 'final' ? 'active' : ''} onClick={() => setStage('final')}>
            Final
          </button>
        </div>
      )}

      {stage === 'league' && (
        <>
          {hasGroups && groupStandings.length > 0 && (
            <div className="match-period-tabs" style={{ marginBottom: '1rem' }}>
              <button
                type="button"
                className={groupView === 'overall' ? 'active' : ''}
                onClick={() => setGroupView('overall')}
              >
                Overall
              </button>
              {groupStandings.map((g) => (
                <button
                  key={g.groupName}
                  type="button"
                  className={groupView === g.groupName ? 'active' : ''}
                  onClick={() => setGroupView(g.groupName)}
                >
                  {g.groupName}
                </button>
              ))}
            </div>
          )}
          <StandingsTable rows={leagueRows} emptyHint={emptyHint} />
        </>
      )}

      {stage === 'knockout' && <KnockoutResultsTable matches={knockoutMatches} />}
      {stage === 'final' && <KnockoutResultsTable matches={finalMatches} />}
    </div>
  );
}

const LEADERBOARD_TABS = [
  { id: 'runs', label: 'Most runs' },
  { id: 'wickets', label: 'Most wickets' },
  { id: 'catches', label: 'Most catches' },
  { id: 'mvp', label: 'MVP' },
];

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
            {type === 'runs' && (
              <>
                <th>Runs</th>
                <th>Balls</th>
              </>
            )}
            {type === 'wickets' && <th>Wkts</th>}
            {type === 'catches' && <th>Catches</th>}
            {type === 'mvp' && (
              <>
                <th>MVP pts</th>
                <th>Runs</th>
                <th>Wkts</th>
                <th>Catches</th>
              </>
            )}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.playerId}>
              <td>{row.position}</td>
              <td>{row.playerName}</td>
              {type === 'runs' && (
                <>
                  <td>{row.runs}</td>
                  <td>{row.balls}</td>
                </>
              )}
              {type === 'wickets' && <td>{row.wickets}</td>}
              {type === 'catches' && <td>{row.catches}</td>}
              {type === 'mvp' && (
                <>
                  <td>{row.mvpPoints}</td>
                  <td>{row.runs}</td>
                  <td>{row.wickets}</td>
                  <td>{row.catches}</td>
                </>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export function TournamentLeaderboardsPanel({
  battingLeaders,
  bowlingLeaders,
  catchesLeaders,
  mvpLeaders,
}) {
  const [leaderView, setLeaderView] = useState('runs');

  const activeRows = useMemo(() => {
    switch (leaderView) {
      case 'wickets':
        return bowlingLeaders;
      case 'catches':
        return catchesLeaders;
      case 'mvp':
        return mvpLeaders;
      default:
        return battingLeaders;
    }
  }, [leaderView, battingLeaders, bowlingLeaders, catchesLeaders, mvpLeaders]);

  return (
    <div className="card" style={{ marginTop: '1rem' }}>
      <h3 style={{ marginTop: 0 }}>Leaderboards</h3>
      <div className="match-period-tabs" style={{ marginBottom: '1rem' }}>
        {LEADERBOARD_TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            className={leaderView === t.id ? 'active' : ''}
            onClick={() => setLeaderView(t.id)}
          >
            {t.label}
          </button>
        ))}
      </div>
      <LeaderboardTable rows={activeRows} type={leaderView} />
      {leaderView === 'mvp' && (
        <p className="field-hint" style={{ marginBottom: 0, marginTop: '1rem' }}>
          MVP points: runs + 25 per wicket + 8 per catch + 12 per stumping/run out, plus strike-rate
          and economy bonuses aligned with T20 league impact ratings (ICC-style composite index).
        </p>
      )}
    </div>
  );
}
