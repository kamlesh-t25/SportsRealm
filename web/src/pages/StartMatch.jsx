import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useApiToast } from '../hooks/useApiToast';
import useDebouncedValue from '../hooks/useDebouncedValue';
import { BALL_TYPES } from '../utils/ballType';

function TeamPick({ label, query, setQuery, results, selected, onSelect, excludeId, onCreate }) {
  const [creating, setCreating] = useState(false);
  const [newName, setNewName] = useState('');
  const [createLoading, setCreateLoading] = useState(false);

  async function handleCreate(e) {
    e.preventDefault();
    if (!newName.trim()) return;
    setCreateLoading(true);
    try {
      const team = await api.createTeam({ name: newName.trim() });
      onCreate?.(team);
      onSelect(team);
      setCreating(false);
      setNewName('');
    } catch {
      /* error handled by parent toast */
    } finally {
      setCreateLoading(false);
    }
  }

  return (
    <div className="field">
      <label>{label}</label>
      {selected ? (
        <div className="profile-team-row">
          <strong>{selected.name}</strong>
          <span className="field-hint">{selected.shortName || ''}</span>
          <button type="button" className="linkish" onClick={() => onSelect(null)}>
            Change
          </button>
        </div>
      ) : creating ? (
        <form onSubmit={handleCreate} style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
          <input
            autoFocus
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            placeholder="Team name…"
            required
            style={{ flex: 1 }}
          />
          <button type="submit" className="btn btn-primary btn-sm" disabled={createLoading}>
            Create
          </button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setCreating(false)}>
            Cancel
          </button>
        </form>
      ) : (
        <>
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search team name…"
            autoComplete="off"
          />
          {query.trim().length === 1 && (
            <p className="field-hint">Type at least 2 characters to search</p>
          )}
          {results.length > 0 && (
            <ul className="team-search-results">
              {results
                .filter((t) => t.id !== excludeId)
                .slice(0, 6)
                .map((t) => (
                  <li key={t.id}>
                    <button type="button" className="linkish" onClick={() => onSelect(t)}>
                      {t.name} ({t.shortName})
                    </button>
                  </li>
                ))}
            </ul>
          )}
          {query.trim().length >= 2 && (
            <p className="field-hint" style={{ marginTop: '0.35rem' }}>
              Not listed?{' '}
              <button type="button" className="linkish" onClick={() => setCreating(true)}>
                Create a new team
              </button>
            </p>
          )}
        </>
      )}
    </div>
  );
}

export default function StartMatch() {
  const navigate = useNavigate();
  const { user } = useAuth();
  const { success, error: toastError } = useApiToast();
  const [loading, setLoading] = useState(false);
  const [homeQuery, setHomeQuery] = useState('');
  const [awayQuery, setAwayQuery] = useState('');
  const [homeResults, setHomeResults] = useState([]);
  const [awayResults, setAwayResults] = useState([]);
  const [homeTeam, setHomeTeam] = useState(null);
  const [awayTeam, setAwayTeam] = useState(null);
  const [scorerMode, setScorerMode] = useState('self');
  const [scorerQuery, setScorerQuery] = useState('');
  const [scorerResults, setScorerResults] = useState([]);
  const [scorerSearching, setScorerSearching] = useState(false);
  const [selectedScorer, setSelectedScorer] = useState(null);
  const debouncedScorerQuery = useDebouncedValue(scorerQuery, 300);
  const [form, setForm] = useState({
    oversPerInnings: 20,
    ballType: 'TENNIS',
    venue: '',
  });

  useEffect(() => {
    if (homeQuery.trim().length < 2) {
      setHomeResults([]);
      return undefined;
    }
    const timer = setTimeout(() => {
      api.searchTeams(homeQuery.trim()).then(setHomeResults).catch(() => setHomeResults([]));
    }, 250);
    return () => clearTimeout(timer);
  }, [homeQuery]);

  useEffect(() => {
    if (awayQuery.trim().length < 2) {
      setAwayResults([]);
      return undefined;
    }
    const timer = setTimeout(() => {
      api.searchTeams(awayQuery.trim()).then(setAwayResults).catch(() => setAwayResults([]));
    }, 250);
    return () => clearTimeout(timer);
  }, [awayQuery]);

  useEffect(() => {
    if (scorerMode !== 'other') {
      setScorerResults([]);
      setScorerSearching(false);
      return undefined;
    }
    const q = debouncedScorerQuery.trim();
    if (q.length < 2) {
      setScorerResults([]);
      setScorerSearching(false);
      return undefined;
    }
    let cancelled = false;
    setScorerSearching(true);
    api
      .searchQuickMatchScorerCandidates(q)
      .then((rows) => {
        if (!cancelled) setScorerResults(rows);
      })
      .catch(() => {
        if (!cancelled) setScorerResults([]);
      })
      .finally(() => {
        if (!cancelled) setScorerSearching(false);
      });
    return () => {
      cancelled = true;
    };
  }, [scorerMode, debouncedScorerQuery]);

  async function submit(e) {
    e.preventDefault();
    if (!homeTeam || !awayTeam) {
      toastError('Select both teams');
      return;
    }
    if (homeTeam.id === awayTeam.id) {
      toastError('Home and away must be different teams');
      return;
    }
    if (!form.oversPerInnings || form.oversPerInnings < 1) {
      toastError('Overs per innings must be at least 1');
      return;
    }
    if (scorerMode === 'other' && !selectedScorer?.email) {
      toastError('Select who will score this match');
      return;
    }
    setLoading(true);
    try {
      const body = {
        homeTeamId: homeTeam.id,
        awayTeamId: awayTeam.id,
        oversPerInnings: form.oversPerInnings,
        ballType: form.ballType,
        venue: form.venue || undefined,
      };
      if (scorerMode === 'other' && selectedScorer?.email) {
        body.scorerEmail = selectedScorer.email;
      }
      const match = await api.createQuickMatch(body);
      const scorerLabel =
        scorerMode === 'other'
          ? selectedScorer.displayName || selectedScorer.email
          : 'you';
      success(`Match created — ${scorerLabel} ${scorerMode === 'other' ? 'is' : 'are'} the scorer.`);
      navigate(`/score/${match.id}`);
    } catch (err) {
      toastError(err);
    } finally {
      setLoading(false);
    }
  }

  return (
    <>
      <div className="page-header">
        <div>
          <h1 style={{ marginBottom: '0.25rem' }}>Start a match</h1>
          <p style={{ margin: 0, color: 'var(--text-muted)' }}>
            Pick two teams and go straight to scoring — no tournament setup required.
          </p>
        </div>
        <Link to="/matches" className="btn btn-secondary btn-sm">
          Back to matches
        </Link>
      </div>

      <form className="card" style={{ marginTop: '1rem', maxWidth: '640px' }} onSubmit={submit}>
        <TeamPick
          label="Home team"
          query={homeQuery}
          setQuery={setHomeQuery}
          results={homeResults}
          selected={homeTeam}
          onSelect={(t) => {
            setHomeTeam(t);
            setHomeQuery('');
            setHomeResults([]);
          }}
          excludeId={awayTeam?.id}
        />
        <TeamPick
          label="Away team"
          query={awayQuery}
          setQuery={setAwayQuery}
          results={awayResults}
          selected={awayTeam}
          onSelect={(t) => {
            setAwayTeam(t);
            setAwayQuery('');
            setAwayResults([]);
          }}
          excludeId={homeTeam?.id}
        />

        <div className="field">
          <label>Scorer</label>
          <div className="filter-check" style={{ marginBottom: '0.5rem' }}>
            <label style={{ display: 'flex', gap: '0.5rem', alignItems: 'center' }}>
              <input
                type="radio"
                name="scorerMode"
                checked={scorerMode === 'self'}
                onChange={() => {
                  setScorerMode('self');
                  setSelectedScorer(null);
                  setScorerQuery('');
                }}
              />
              <span>I will score ({user?.displayName || user?.email || 'you'})</span>
            </label>
          </div>
          <div className="filter-check">
            <label style={{ display: 'flex', gap: '0.5rem', alignItems: 'center' }}>
              <input
                type="radio"
                name="scorerMode"
                checked={scorerMode === 'other'}
                onChange={() => setScorerMode('other')}
              />
              <span>Assign someone else</span>
            </label>
          </div>
          {scorerMode === 'other' && (
            <div style={{ marginTop: '0.75rem' }}>
              {selectedScorer ? (
                <div className="profile-team-row">
                  <strong>{selectedScorer.displayName || selectedScorer.email}</strong>
                  <span className="field-hint">{selectedScorer.email}</span>
                  <button
                    type="button"
                    className="linkish"
                    onClick={() => {
                      setSelectedScorer(null);
                      setScorerQuery('');
                    }}
                  >
                    Change
                  </button>
                </div>
              ) : (
                <>
                  <input
                    value={scorerQuery}
                    onChange={(e) => setScorerQuery(e.target.value)}
                    placeholder="Search by email or name…"
                    autoComplete="off"
                  />
                  {scorerSearching && <p className="field-hint">Searching…</p>}
                  {!scorerSearching &&
                    debouncedScorerQuery.trim().length >= 2 &&
                    scorerResults.length === 0 && (
                      <p className="field-hint">No registered users match that search.</p>
                    )}
                  {scorerResults.length > 0 && (
                    <ul className="scorer-search-results">
                      {scorerResults.map((candidate) => (
                        <li key={candidate.userId}>
                          <button
                            type="button"
                            className="scorer-search-result"
                            onClick={() => {
                              setSelectedScorer(candidate);
                              setScorerQuery('');
                              setScorerResults([]);
                            }}
                          >
                            <strong>{candidate.displayName || candidate.email}</strong>
                            <span>{candidate.email}</span>
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                </>
              )}
            </div>
          )}
          <p className="field-hint" style={{ marginTop: '0.5rem' }}>
            One scorer per match. Org admins can still open the scorer pad if needed.
          </p>
        </div>

        <div className="field">
          <label>Overs per innings</label>
          <input
            type="number"
            min={1}
            max={50}
            value={form.oversPerInnings}
            onChange={(e) => setForm({ ...form, oversPerInnings: Number(e.target.value) })}
            style={{ maxWidth: '8rem' }}
          />
        </div>

        <div className="field">
          <label>Ball type</label>
          <select
            value={form.ballType}
            onChange={(e) => setForm({ ...form, ballType: e.target.value })}
          >
            {BALL_TYPES.map((b) => (
              <option key={b.value} value={b.value}>
                {b.label}
              </option>
            ))}
          </select>
        </div>

        <div className="field">
          <label>Venue (optional)</label>
          <input
            value={form.venue}
            onChange={(e) => setForm({ ...form, venue: e.target.value })}
            placeholder="e.g. College ground"
          />
        </div>

        <p className="field-hint">
          You must be an active member of at least one of the teams. Stats count toward career totals.
        </p>

        <div className="form-actions">
          <button type="submit" className="btn btn-primary" disabled={loading || !homeTeam || !awayTeam}>
            {loading ? 'Creating…' : 'Create & score'}
          </button>
        </div>
      </form>
    </>
  );
}
