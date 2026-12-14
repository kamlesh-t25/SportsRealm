export default function MatchMvpPanel({
  rows = [],
  motmPlayerId,
  onPlayerClick,
  emptyMessage = 'No MVP data available.',
  compact = false,
}) {
  if (!rows.length) {
    return <p className="list-empty">{emptyMessage}</p>;
  }

  const maxPoints = Math.max(1, ...rows.map((row) => row.mvpPoints || 0));
  const motmId = motmPlayerId == null ? null : String(motmPlayerId);

  return (
    <section className={`match-mvp-panel${compact ? ' match-mvp-panel--compact' : ''}`}>
      {!compact && <h3 className="match-mvp-section-title">Match MVP</h3>}
      <div className="match-mvp-grid">
        {rows.map((row) => {
          const isMotm = motmId != null && String(row.playerId) === motmId;
          const progress = Math.max(0, Math.min(100, (row.mvpPoints / maxPoints) * 100));
          return (
            <article
              className={`match-mvp-card${row.rank === 1 ? ' match-mvp-card--winner' : ''}${isMotm ? ' match-mvp-card--motm' : ''}`}
              key={row.playerId}
            >
              <div className="match-mvp-card-rank">#{row.rank}</div>
              <button
                type="button"
                className="match-mvp-card-main"
                onClick={() => onPlayerClick?.(row.playerId)}
                disabled={!onPlayerClick || row.playerId == null}
              >
                <div className="match-mvp-card-body">
                  <div className="match-mvp-card-head">
                    <strong>{row.playerName || row.playerShortName || 'Player'}</strong>
                    {row.rank === 1 && <span className="match-mvp-winner-badge">Top performer</span>}
                    {isMotm && <span className="match-mvp-motm-badge">Player of the match</span>}
                  </div>
                  {row.teamName && <span className="match-mvp-team">{row.teamName}</span>}
                  <div className="match-mvp-stats">
                    <span className="match-mvp-stat">
                      <span className="match-mvp-stat-label">Runs</span>
                      <strong className="match-mvp-stat-value">{row.runs}</strong>
                    </span>
                    <span className="match-mvp-stat">
                      <span className="match-mvp-stat-label">Wickets</span>
                      <strong className="match-mvp-stat-value">{row.wickets}</strong>
                    </span>
                    <span className="match-mvp-stat">
                      <span className="match-mvp-stat-label">Balls faced</span>
                      <strong className="match-mvp-stat-value">{row.balls}</strong>
                    </span>
                  </div>
                </div>
                <span className="match-mvp-points">
                  <strong className="match-mvp-points-num">{row.mvpPoints}</strong>
                  <span className="match-mvp-points-label">points</span>
                </span>
              </button>
              <div className="match-mvp-bar-track" aria-hidden="true">
                <div className="match-mvp-bar-fill" style={{ width: `${progress}%` }} />
              </div>
            </article>
          );
        })}
      </div>
    </section>
  );
}
