import Modal from './Modal';

/**
 * Tap-to-select player list for scorer flows (next bowler, fielder, batsman).
 */
export default function PlayerPickModal({
  open,
  title,
  hint,
  players = [],
  excludeIds = [],
  required = false,
  elevated = false,
  getExtra,
  onPick,
  onClose,
}) {
  const excluded = new Set(excludeIds.map((id) => Number(id)).filter((id) => !Number.isNaN(id)));
  const rows = players.filter((p) => !excluded.has(Number(p.id)));

  function handleClose() {
    if (required) return;
    onClose?.();
  }

  return (
    <Modal open={open} title={title} onClose={handleClose} dismissible={!required} elevated={elevated || required}>
      {hint ? (
        <p className="field-hint" style={{ marginTop: 0 }}>
          {hint}
        </p>
      ) : null}
      {required ? (
        <p className="field-hint" style={{ marginBottom: '0.75rem', color: 'var(--warning)' }}>
          Select a bowler to continue scoring.
        </p>
      ) : null}
      {rows.length === 0 ? (
        <p className="field-hint">No players available.</p>
      ) : (
        <ul className="player-pick-list">
          {rows.map((p) => {
            const extra = getExtra ? getExtra(p) : null;
            return (
              <li key={p.id}>
                <button type="button" className={`player-pick-item${extra ? ' player-pick-item--stats' : ''}`} onClick={() => onPick(p)}>
                  <strong className="player-pick-name">{p.name}</strong>
                  {extra && <span className="player-pick-stat">{extra}</span>}
                </button>
              </li>
            );
          })}
        </ul>
      )}
      {!required ? (
        <div className="form-actions">
          <button type="button" className="btn btn-secondary btn-sm" onClick={handleClose}>
            Cancel
          </button>
        </div>
      ) : null}
    </Modal>
  );
}
