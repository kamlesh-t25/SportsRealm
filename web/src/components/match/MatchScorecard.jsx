function formatOvers(overs, balls) {
  return `${overs ?? 0}.${balls ?? 0}`;
}

export function formatMatchDate(value) {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date);
}

function PlayerName({ player, onPlayerClick }) {
  const name = player.name || player.shortName || 'Player';
  return onPlayerClick && player.playerId != null ? (
    <button
      type="button"
      className="match-overview-link"
      onClick={() => onPlayerClick(player.playerId)}
    >
      {name}
    </button>
  ) : (
    <span>{name}</span>
  );
}

function InningsCard({ innings, liveState, onPlayerClick }) {
  const batters = innings.batters || [];
  const bowlers = innings.bowlers || [];
  const extras = innings.extras;
  const liveInnings = Number(liveState?.innings) === Number(innings.inningsNumber);
  const strikerId = liveInnings ? String(liveState?.strikerId ?? '') : '';
  const nonStrikerId = liveInnings ? String(liveState?.nonStrikerId ?? '') : '';

  return (
    <article className="card scorecard-panel">
      <header className="scorecard-team-header">
        <h3>{innings.battingTeamName || innings.inningsTitle || `Innings ${innings.inningsNumber}`}</h3>
        <strong className="scorecard-team-total">
          {innings.totalDisplay || `${innings.totalRuns}/${innings.totalWickets}`}
        </strong>
      </header>
      {liveInnings && liveState?.target != null && (
        <p className="scorecard-live-target">Target: {liveState.target}</p>
      )}
      <section className="scorecard-section">
        <h4>Batting</h4>
        <div className="scorecard-table-wrap">
          <table className="scorecard-table scorecard-table--batting">
            <thead>
              <tr><th>Batter</th><th>R</th><th>B</th><th>4s</th><th>6s</th><th>SR</th></tr>
            </thead>
            <tbody>
              {batters.map((batter) => {
                const active = String(batter.playerId) === strikerId || String(batter.playerId) === nonStrikerId;
                return (
                  <tr
                    key={batter.playerId ?? batter.name}
                    className={`${active ? 'scorecard-row-active ' : ''}${batter.out ? 'scorecard-row-out' : ''}`}
                  >
                    <td className="scorecard-batter-col">
                      <div className="scorecard-batter-identity">
                        <div className="scorecard-batter-text">
                          <span className="scorecard-batter-name">
                            <PlayerName player={batter} onPlayerClick={onPlayerClick} />
                            {active && <span className="scorecard-crease-star" aria-label="At the crease">*</span>}
                          </span>
                          {batter.dismissal && <span className="scorecard-dismissal">{batter.dismissal}</span>}
                        </div>
                      </div>
                    </td>
                    <td>{batter.runs}</td><td>{batter.balls}</td><td>{batter.fours}</td><td>{batter.sixes}</td>
                    <td>{batter.strikeRate == null ? '—' : Number(batter.strikeRate).toFixed(1)}</td>
                  </tr>
                );
              })}
            </tbody>
            {extras && (
              <tfoot>
                <tr className="scorecard-extras-row">
                  <td colSpan="6">Extras: {extras.total} {extras.detailLine && <span className="scorecard-extras-detail">({extras.detailLine})</span>}</td>
                </tr>
                <tr className="scorecard-total-row">
                  <td colSpan="6">Total: {innings.totalRuns}/{innings.totalWickets} ({formatOvers(innings.overs, innings.balls)} overs)</td>
                </tr>
              </tfoot>
            )}
          </table>
        </div>
      </section>
      {innings.yetToBat?.length > 0 && (
        <p className="scorecard-yet-to-bat"><strong>Yet to bat:</strong> {innings.yetToBat.join(', ')}</p>
      )}
      {innings.fallOfWickets?.length > 0 && (
        <p className="scorecard-fow">
          <strong>Fall of wickets:</strong>{' '}
          {innings.fallOfWickets.map((wicket) => wicket.label || `${wicket.runs}/${wicket.wicketNumber} (${wicket.overDisplay})`).join(', ')}
        </p>
      )}
      {bowlers.length > 0 && (
        <section className="scorecard-section">
          <h4>Bowling</h4>
          <div className="scorecard-table-wrap">
            <table className="scorecard-table">
              <thead><tr><th>Bowler</th><th>O</th><th>M</th><th>R</th><th>W</th><th>Eco</th></tr></thead>
              <tbody>
                {bowlers.map((bowler) => (
                  <tr key={bowler.playerId ?? bowler.name}>
                    <td className="scorecard-batter-col"><PlayerName player={bowler} onPlayerClick={onPlayerClick} /></td>
                    <td>{bowler.overs}</td><td>{bowler.maidens}</td><td>{bowler.runs}</td><td>{bowler.wickets}</td>
                    <td>{bowler.economy == null ? '—' : Number(bowler.economy).toFixed(2)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </article>
  );
}

export default function MatchScorecard({
  innings = [],
  selectedInnings,
  onSelectInnings,
  liveState,
  onPlayerClick,
}) {
  const selected = innings.find((item) => Number(item.inningsNumber) === Number(selectedInnings)) || innings[0];
  if (!selected) return null;

  return (
    <div className="scorecard-panel">
      {innings.length > 1 && (
        <div className="scorecard-innings-tabs" role="tablist" aria-label="Innings">
          {innings.map((item) => (
            <button
              type="button"
              role="tab"
              aria-selected={Number(item.inningsNumber) === Number(selected.inningsNumber)}
              className={Number(item.inningsNumber) === Number(selected.inningsNumber) ? 'active' : ''}
              key={item.inningsNumber}
              onClick={() => onSelectInnings?.(item.inningsNumber)}
            >
              {item.inningsTitle || `${item.battingTeamName || 'Innings'} ${item.inningsNumber}`}
            </button>
          ))}
        </div>
      )}
      <InningsCard innings={selected} liveState={liveState} onPlayerClick={onPlayerClick} />
    </div>
  );
}
