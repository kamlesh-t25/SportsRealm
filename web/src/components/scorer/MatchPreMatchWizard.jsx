import { useEffect, useMemo, useState } from 'react';

const XI_SIZE = 11;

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
  loading,
  padLocked,
}) {
  const isHome = phase === 'playingXiHome';
  const teamName = isHome ? match.homeTeamName : match.awayTeamName;
  const players = isHome ? homeSquad : awaySquad;
  const initialIds = useMemo(
    () => (isHome ? playingXi?.homePlayerIds : playingXi?.awayPlayerIds) || [],
    [isHome, playingXi?.homePlayerIds, playingXi?.awayPlayerIds],
  );
  const [selectedIds, setSelectedIds] = useState(initialIds.map(String));

  useEffect(() => {
    setSelectedIds(initialIds.map(String));
  }, [initialIds]);

  function togglePlayer(playerId) {
    const id = String(playerId);
    setSelectedIds((current) =>
      current.includes(id)
        ? current.filter((selectedId) => selectedId !== id)
        : current.length < XI_SIZE
          ? [...current, id]
          : current,
    );
  }

  if (phase === 'toss') {
    return (
      <section className="card" style={{ marginTop: '1rem' }}>
        <h3>Record the toss</h3>
        <div className="field">
          <label htmlFor="toss-winner">Toss winner</label>
          <select
            id="toss-winner"
            value={tossWinner}
            onChange={(event) => onTossWinnerChange(event.target.value)}
          >
            <option value="">Select a team</option>
            <option value={match.homeTeamId}>{match.homeTeamName}</option>
            <option value={match.awayTeamId}>{match.awayTeamName}</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="toss-election">Elected to</label>
          <select
            id="toss-election"
            value={tossElected}
            onChange={(event) => onTossElectedChange(event.target.value)}
          >
            <option value="BAT">Bat</option>
            <option value="BOWL">Bowl</option>
          </select>
        </div>
        <button
          type="button"
          className="btn btn-primary"
          onClick={onRecordToss}
          disabled={loading || padLocked || !tossWinner}
        >
          Record toss
        </button>
      </section>
    );
  }

  return (
    <section className="card" style={{ marginTop: '1rem' }}>
      <h3>{teamName} playing XI</h3>
      <p className="field-hint">
        Select exactly {XI_SIZE} players ({selectedIds.length}/{XI_SIZE} selected).
      </p>
      {players.length === 0 ? (
        <p className="list-empty">No players are available in this team&apos;s squad.</p>
      ) : (
        <div className="playing-xi-list">
          {players.map((player) => {
            const checked = selectedIds.includes(String(player.id));
            const unavailable = !checked && selectedIds.length >= XI_SIZE;
            return (
              <label className="playing-xi-option" key={player.id}>
                <input
                  type="checkbox"
                  checked={checked}
                  disabled={loading || padLocked || unavailable}
                  onChange={() => togglePlayer(player.id)}
                />
                <span>{player.name}</span>
              </label>
            );
          })}
        </div>
      )}
      <button
        type="button"
        className="btn btn-primary"
        onClick={() => (isHome ? onSaveHomeXi : onSaveAwayXi)(selectedIds.map(Number))}
        disabled={loading || padLocked || selectedIds.length !== XI_SIZE}
      >
        Confirm {isHome ? 'home' : 'away'} playing XI
      </button>
    </section>
  );
}
