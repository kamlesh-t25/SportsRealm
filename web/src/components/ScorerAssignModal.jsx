import { useEffect, useState } from 'react';
import Modal from './Modal';
import useDebouncedValue from '../hooks/useDebouncedValue';

export default function ScorerAssignModal({
  open,
  match,
  onClose,
  onAssign,
  assigning,
  searchCandidates,
}) {
  const [email, setEmail] = useState('');
  const [results, setResults] = useState([]);
  const [searching, setSearching] = useState(false);
  const debouncedQuery = useDebouncedValue(email, 300);
  const hasScorer = (match?.scorers?.length ?? 0) > 0;
  const currentScorer = hasScorer
    ? match.scorers.map((s) => s.displayName || s.email).join(', ')
    : null;

  useEffect(() => {
    if (!open) {
      setEmail('');
      setResults([]);
      return undefined;
    }
    const q = debouncedQuery.trim();
    if (!searchCandidates || q.length < 2) {
      setResults([]);
      setSearching(false);
      return undefined;
    }
    let cancelled = false;
    setSearching(true);
    searchCandidates(q)
      .then((rows) => {
        if (!cancelled) setResults(rows);
      })
      .catch(() => {
        if (!cancelled) setResults([]);
      })
      .finally(() => {
        if (!cancelled) setSearching(false);
      });
    return () => {
      cancelled = true;
    };
  }, [open, debouncedQuery, searchCandidates]);

  if (!open || !match) return null;

  return (
    <Modal open={open} title={hasScorer ? 'Update scorer' : 'Assign scorer'} onClose={onClose}>
      <p style={{ marginTop: 0, color: 'var(--text-muted)' }}>
        {match.homeTeamName} vs {match.awayTeamName}
      </p>
      <p className="field-hint">
        One scorer per match. Org admins can always open the scorer pad; the assigned scorer handles
        day-to-day scoring. Search by email or name — the user must have a SportRealm account.
      </p>
      {currentScorer && (
        <p className="field-hint">
          Current scorer: <strong>{currentScorer}</strong>
        </p>
      )}
      <div className="field">
        <label>Search user</label>
        <input
          type="search"
          value={email}
          placeholder="Type email or name…"
          onChange={(e) => setEmail(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && email.trim()) {
              e.preventDefault();
              onAssign(email.trim());
            }
          }}
          autoFocus
        />
      </div>
      {searching && <p className="field-hint">Searching…</p>}
      {!searching && debouncedQuery.trim().length >= 2 && results.length === 0 && (
        <p className="field-hint">No registered users match that search.</p>
      )}
      {results.length > 0 && (
        <ul className="scorer-search-results">
          {results.map((user) => (
            <li key={user.userId}>
              <button
                type="button"
                className="scorer-search-result"
                disabled={assigning}
                onClick={() => onAssign(user.email)}
              >
                <strong>{user.displayName || user.email}</strong>
                <span>{user.email}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      <div className="form-actions">
        <button
          type="button"
          className="btn btn-primary btn-sm"
          disabled={assigning || !email.trim()}
          onClick={() => onAssign(email.trim())}
        >
          {assigning ? 'Saving…' : hasScorer ? 'Update scorer' : 'Assign scorer'}
        </button>
        <button type="button" className="btn btn-secondary btn-sm" onClick={onClose}>
          Cancel
        </button>
      </div>
    </Modal>
  );
}
