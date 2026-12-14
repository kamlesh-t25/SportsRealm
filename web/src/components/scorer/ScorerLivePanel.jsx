import MatchBallFeed from '../match/MatchBallFeed';

function playerStats(state, playerId, runs, balls) {
  const stats = state?.playerStats?.[playerId] ?? state?.playerStats?.[String(playerId)] ?? {};
  return {
    runs: runs ?? stats.runs ?? 0,
    balls: balls ?? stats.balls ?? 0,
  };
}

function CreaseCard({ role, player, stats, active, onChange, disabled }) {
  return (
    <div className={`scorer-crease-card${active ? ' scorer-crease-card--striker' : ''}`}>
      <div className="scorer-crease-card-head">
        <span className="scorer-crease-role">{role}</span>
        {active && <span className="scorer-crease-badge" aria-label="On strike">*</span>}
      </div>
      <strong className="scorer-crease-name">{player?.name || '—'}</strong>
      <span className="scorer-crease-figures">
        {stats.runs} <span className="scorer-crease-balls">({stats.balls} balls)</span>
      </span>
      {onChange && (
        <button
          type="button"
          className="btn btn-secondary btn-sm scorer-crease-action"
          onClick={onChange}
          disabled={disabled}
        >
          Change bowler
        </button>
      )}
    </div>
  );
}

export default function ScorerLivePanel({
  state,
  displayBowler,
  crr,
  rrr,
  onChangeBowler,
  changeBowlerDisabled,
  showChangeBowler,
  matchId,
  ballFeedSync,
  scorecardInnings,
  matchStopped,
  bowlingSquad,
}) {
  const striker = playerStats(state, state.strikerId, state.strikerRuns, state.strikerBalls);
  const nonStriker = playerStats(state, state.nonStrikerId, state.nonStrikerRuns, state.nonStrikerBalls);
  const bowler = bowlingSquad.find((player) => Number(player.id) === Number(displayBowler.id));

  return (
    <section className="card scorer-live-panel" aria-label="Live match score">
      {state.superOverActive && (
        <span className="badge badge-live scorer-live-so-badge">Super over</span>
      )}
      <div className="scorer-live-score">
        <div className="scorer-live-score-main">
          <strong className="scorer-live-runs">{state.runs}/{state.wickets}</strong>
          <span className="scorer-live-overs">
            {state.overs}.{state.balls} overs
          </span>
          {state.target != null && (
            <span className="scorer-live-target">Target {state.target}</span>
          )}
        </div>
        <div className="scorer-live-rates">
          <span className="scorer-rate-pill">
            <span className="scorer-rate-label">CRR</span>
            <strong>{crr == null ? '—' : crr.toFixed(2)}</strong>
          </span>
          {rrr != null && (
            <span className="scorer-rate-pill scorer-rate-pill--chase">
              <span className="scorer-rate-label">RRR</span>
              <strong>{rrr.toFixed(2)}</strong>
            </span>
          )}
        </div>
      </div>
      {state.rainNotes && <p className="field-hint">{state.rainNotes}</p>}
      <div className="scorer-live-crease">
        <CreaseCard
          role="Striker"
          player={{ name: state.strikerName }}
          stats={striker}
          active
        />
        <CreaseCard
          role="Non-striker"
          player={{ name: state.nonStrikerName }}
          stats={nonStriker}
        />
        <CreaseCard
          role="Bowler"
          player={{ name: bowler?.name || displayBowler.name }}
          stats={{ runs: displayBowler.runs ?? 0, balls: state.bowlerBalls ?? 0 }}
          onChange={showChangeBowler ? onChangeBowler : null}
          disabled={changeBowlerDisabled}
        />
      </div>
      <div className="scorer-live-ball-feed">
        <MatchBallFeed
          matchId={matchId}
          isLive={!matchStopped}
          liveState={state}
          scorecardInnings={scorecardInnings}
          feedResyncToken={ballFeedSync}
          embedded
          matchStarted
        />
      </div>
    </section>
  );
}
