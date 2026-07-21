export default function MatchMvpPanel({ rows = [], motmPlayerId, onPlayerClick, emptyMessage = 'No MVP data available.' }) {
  if (!rows.length) {
    return (
      <div className="card" style={{ marginTop: '1rem' }}>
        <p className="list-empty">{emptyMessage}</p>
      </div>
    );
  }

  return (
    <div className="card" style={{ marginTop: '1rem' }}>
      <h3 style={{ marginTop: 0 }}>MVP leaderboard</h3>
      <div style={{ display: 'grid', gap: '0.75rem' }}>
        {rows.map((row) => {
          const isMotm = String(row.playerId) === String(motmPlayerId);
          return (
            <div key={row.playerId} style={{ border: '1px solid var(--border-color, #e5e7eb)', borderRadius: '0.75rem', padding: '0.75rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: '0.75rem', alignItems: 'center', flexWrap: 'wrap' }}>
                <button
                  type="button"
                  onClick={() => onPlayerClick?.(row.playerId)}
                  style={{ background: 'none', border: 0, padding: 0, color: 'inherit', cursor: 'pointer', textAlign: 'left' }}
                >
                  <strong>{row.rank}. {row.playerName || `Player ${row.playerId}`}</strong>
                </button>
                {isMotm ? <span className="badge badge-live">MOTM</span> : null}
              </div>
              <div style={{ marginTop: '0.35rem', color: 'var(--text-muted)' }}>
                {row.teamName || 'Team'} · {row.mvpPoints ?? 0} pts · {row.runs ?? 0} runs · {row.wickets ?? 0} wickets
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
