export default function ScorerLivePanel({
  state,
  displayBowler,
  crr,
  rrr,
  onChangeBowler,
  changeBowlerDisabled = false,
  showChangeBowler = true,
  matchId,
  ballFeedSync,
  scorecardInnings = [],
  matchStopped = false,
  bowlingSquad = [],
}) {
  const runs = state?.runs ?? 0;
  const wickets = state?.wickets ?? 0;
  const overs = state?.overs ?? 0;
  const balls = state?.balls ?? 0;
  const target = state?.target ?? null;

  return (
    <div className="card" style={{ marginBottom: '1rem' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap' }}>
        <h3 style={{ margin: 0 }}>Live score</h3>
        {matchStopped ? <span className="badge badge-upcoming">Paused</span> : <span className="badge badge-live">In play</span>}
      </div>
      <div style={{ marginTop: '0.75rem', display: 'flex', gap: '0.75rem', flexWrap: 'wrap' }}>
        <span style={{ fontSize: '1.15rem', fontWeight: 700 }}>{runs}/{wickets}</span>
        <span style={{ color: 'var(--text-muted)' }}>{overs}.{balls} overs</span>
        {crr != null ? <span>CRR {crr}</span> : null}
        {rrr != null ? <span>RRR {rrr}</span> : null}
        {target != null ? <span>Target {target}</span> : null}
      </div>
      {displayBowler ? (
        <p style={{ marginTop: '0.75rem', marginBottom: 0 }}>
          Bowling: <strong>{displayBowler.name || '—'}</strong>
        </p>
      ) : null}
      {showChangeBowler ? (
        <button type="button" className="btn btn-secondary btn-sm" style={{ marginTop: '0.75rem' }} onClick={onChangeBowler} disabled={changeBowlerDisabled}>
          Change bowler
        </button>
      ) : null}
      <p className="field-hint" style={{ marginTop: '0.75rem', marginBottom: 0 }}>
        Match ID {matchId || '—'} · {scorecardInnings?.length || 0} innings loaded · {bowlingSquad.length} bowling options available
      </p>
    </div>
  );
}
