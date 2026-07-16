export default function MatchPreMatchWizard({
  match,
  playingXi,
  homeSquad = [],
  awaySquad = [],
  phase,
  tossWinner,
  tossElected,
  onTossWinnerChange,
  onTossElectedChange,
  onSaveHomeXi,
  onSaveAwayXi,
  onRecordToss,
  loading = false,
  padLocked = false,
}) {
  const phaseLabel = phase || 'setup';
  const homeLabel = match?.homeTeamName || 'Home team';
  const awayLabel = match?.awayTeamName || 'Away team';

  return (
    <div className="card" style={{ marginTop: '1rem' }}>
      <h3 style={{ marginTop: 0 }}>Pre-match setup</h3>
      <p className="field-hint" style={{ marginTop: 0 }}>
        Phase: <strong>{phaseLabel}</strong>
      </p>
      <p style={{ marginBottom: '0.75rem' }}>
        {homeLabel} vs {awayLabel}
      </p>
      <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
        <button type="button" className="btn btn-secondary btn-sm" onClick={onSaveHomeXi} disabled={loading || padLocked}>
          Save home XI
        </button>
        <button type="button" className="btn btn-secondary btn-sm" onClick={onSaveAwayXi} disabled={loading || padLocked}>
          Save away XI
        </button>
      </div>
      <div style={{ marginTop: '0.75rem' }}>
        <label>Toss winner</label>
        <select value={tossWinner || ''} onChange={(e) => onTossWinnerChange?.(e.target.value)} style={{ display: 'block', width: '100%', marginTop: '0.25rem' }}>
          <option value="">Select team</option>
          <option value={match?.homeTeamId}>{homeLabel}</option>
          <option value={match?.awayTeamId}>{awayLabel}</option>
        </select>
      </div>
      <div style={{ marginTop: '0.75rem' }}>
        <label>Decision</label>
        <select value={tossElected || ''} onChange={(e) => onTossElectedChange?.(e.target.value)} style={{ display: 'block', width: '100%', marginTop: '0.25rem' }}>
          <option value="">Select decision</option>
          <option value="BAT">Bat</option>
          <option value="BOWL">Bowl</option>
        </select>
      </div>
      <button type="button" className="btn btn-primary" style={{ marginTop: '0.75rem' }} onClick={onRecordToss} disabled={loading || padLocked}>
        Record toss
      </button>
      <p className="field-hint" style={{ marginTop: '0.75rem', marginBottom: 0 }}>
        Home XI: {homeSquad.length} players · Away XI: {awaySquad.length} players
      </p>
    </div>
  );
}
