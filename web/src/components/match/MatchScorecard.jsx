import { useMemo } from 'react';

function formatScoreValue(value) {
  if (value == null || value === '') return '—';
  return value;
}

function formatOvers(overs, balls) {
  if (overs == null && balls == null) return '—';
  return `${overs ?? 0}.${balls ?? 0}`;
}

export function formatMatchDate(value) {
  if (!value) return 'TBD';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString([], {
    dateStyle: 'medium',
    timeStyle: 'short',
  });
}

function renderBattingTable(innings, onPlayerClick) {
  const batting = innings?.batting || [];
  return (
    <div className="card" style={{ marginTop: '0.75rem' }}>
      <h4 style={{ marginTop: 0 }}>Batting</h4>
      <div style={{ overflowX: 'auto' }}>
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr>
              <th style={{ textAlign: 'left', padding: '0.35rem 0.5rem' }}>Player</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>R</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>B</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>4s</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>6s</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>SR</th>
            </tr>
          </thead>
          <tbody>
            {batting.map((row) => (
              <tr key={row.playerId || row.playerName}>
                <td style={{ padding: '0.35rem 0.5rem' }}>
                  <button
                    type="button"
                    onClick={() => onPlayerClick?.(row.playerId)}
                    style={{ background: 'none', border: 0, padding: 0, color: 'inherit', cursor: row.playerId ? 'pointer' : 'default', textAlign: 'left' }}
                  >
                    {row.playerName || 'Unknown'}
                  </button>
                </td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatScoreValue(row.runs)}</td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatScoreValue(row.balls)}</td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatScoreValue(row.fours)}</td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatScoreValue(row.sixes)}</td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatScoreValue(row.strikeRate)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function renderBowlingTable(innings) {
  const bowling = innings?.bowling || [];
  return (
    <div className="card" style={{ marginTop: '0.75rem' }}>
      <h4 style={{ marginTop: 0 }}>Bowling</h4>
      <div style={{ overflowX: 'auto' }}>
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr>
              <th style={{ textAlign: 'left', padding: '0.35rem 0.5rem' }}>Player</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>O</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>M</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>R</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>W</th>
              <th style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>Eco</th>
            </tr>
          </thead>
          <tbody>
            {bowling.map((row) => (
              <tr key={row.playerId || row.playerName}>
                <td style={{ padding: '0.35rem 0.5rem' }}>{row.playerName || 'Unknown'}</td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatOvers(row.overs, row.balls)}</td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatScoreValue(row.maidens)}</td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatScoreValue(row.runsConceded)}</td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatScoreValue(row.wickets)}</td>
                <td style={{ textAlign: 'right', padding: '0.35rem 0.5rem' }}>{formatScoreValue(row.economy)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

export default function MatchScorecard({
  innings = [],
  selectedInnings = 0,
  onSelectInnings,
  homeSquad = [],
  awaySquad = [],
  liveState,
  isLive = false,
  onPlayerClick,
}) {
  const activeInnings = useMemo(() => innings[selectedInnings] || innings[0] || null, [innings, selectedInnings]);

  return (
    <div className="card" style={{ marginTop: '1rem' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap' }}>
        <h3 style={{ margin: 0 }}>Scorecard</h3>
        {isLive && liveState && (
          <span className="badge badge-live">Live</span>
        )}
      </div>

      {innings.length > 1 && (
        <div style={{ marginTop: '0.75rem', display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
          {innings.map((inning, index) => (
            <button
              key={inning?.inningsNumber ?? index}
              type="button"
              className={index === selectedInnings ? 'btn btn-primary btn-sm' : 'btn btn-secondary btn-sm'}
              onClick={() => onSelectInnings?.(index)}
            >
              {inning?.inningsTitle || `Innings ${index + 1}`}
            </button>
          ))}
        </div>
      )}

      {activeInnings ? (
        <div style={{ marginTop: '1rem' }}>
          <p style={{ marginTop: 0, marginBottom: '0.75rem', fontWeight: 600 }}>
            {activeInnings.inningsTitle || `Innings ${activeInnings.inningsNumber || 1}`}
          </p>
          <p style={{ margin: '0 0 0.75rem', color: 'var(--text-muted)' }}>
            {activeInnings.battingTeamName || 'Batting team'} {activeInnings.totalDisplay || '—'}
          </p>
          {renderBattingTable(activeInnings, onPlayerClick)}
          {renderBowlingTable(activeInnings)}
        </div>
      ) : (
        <p className="field-hint" style={{ marginTop: '1rem' }}>
          Scorecard details will appear once the match has started.
        </p>
      )}

      {homeSquad.length > 0 || awaySquad.length > 0 ? (
        <p className="field-hint" style={{ marginTop: '1rem' }}>
          Squad data available for this match.
        </p>
      ) : null}
    </div>
  );
}
