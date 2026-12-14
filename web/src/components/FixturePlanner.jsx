import { useEffect, useMemo, useRef, useState } from 'react';
import { IconActionButton } from './ActionIcons';
import Pagination, { paginateItems } from './Pagination';
import { api } from '../api/client';
import { useApiToast } from '../hooks/useApiToast';
import { useConfirmDialog } from './ConfirmDialog';
import {
  groupLabels,
  groupsNeedRebalance,
  maxAdvancePerGroup,
  maxAllowedGroups,
  planGroupCountNeedsClamp,
  resolveGroupCount,
  selectableGroupCounts,
  teamsByGroup,
} from '../util/tournamentGroups';
import { formatMatchWhen } from '../util/matchDates';

export const FIXTURE_FORMATS = [
  {
    id: 'SINGLE_ROUND_ROBIN',
    label: 'Single league (round robin)',
    hint: 'Auto-generates who plays whom — set date, time & venue on the Matches tab.',
  },
  {
    id: 'GROUP_ROUND_ROBIN',
    label: 'Groups + round robin',
    hint: 'Group stage matchups only — assign groups below, then generate.',
  },
  {
    id: 'GROUP_THEN_KNOCKOUT',
    label: 'Groups → knockout playoffs',
    hint: 'Group stage first; playoffs after group matches finish.',
  },
  {
    id: 'KNOCKOUT',
    label: 'Knockout bracket',
    hint: 'Single-elimination matchups — winners auto-fill the next round.',
  },
  {
    id: 'MANUAL',
    label: 'Build fixtures manually',
    hint: 'Add each match yourself with date, time, and venue.',
  },
];

const defaultPlan = {
  format: 'SINGLE_ROUND_ROBIN',
  advancePerGroup: 2,
  groupCount: 0,
};

const PREVIEW_PAGE_SIZE = 12;

function previewWhenLabel(scheduledAt) {
  return formatMatchWhen(scheduledAt) ?? 'TBD — set on Matches tab';
}

export function normalizePlan(plan, teamCount = 0) {
  if (!plan) return { ...defaultPlan };
  let groupCount = plan.groupCount ?? defaultPlan.groupCount;
  if (teamCount >= 2 && groupCount > 0) {
    groupCount = Math.min(groupCount, maxAllowedGroups(teamCount));
  }
  const format = plan.format ?? defaultPlan.format;
  let advancePerGroup = plan.advancePerGroup ?? defaultPlan.advancePerGroup;
  if (teamCount >= 2 && format === 'GROUP_THEN_KNOCKOUT') {
    advancePerGroup = Math.min(
      Math.max(1, advancePerGroup),
      maxAdvancePerGroup(teamCount, groupCount)
    );
  }
  return {
    ...defaultPlan,
    ...plan,
    format,
    groupCount,
    advancePerGroup,
  };
}

export default function FixturePlanner({
  tournamentId,
  registeredTeams = [],
  onMatchesChange,
  onError,
  onTeamsChange,
  onGoToTeams,
  compact = false,
  wizardMode = false,
  canManage = true,
  initialPlan = null,
}) {
  const { success, info, error: toastError } = useApiToast();
  const { confirm, ConfirmDialogPortal } = useConfirmDialog();
  const notifyError = onError ?? toastError;
  const [plan, setPlan] = useState(() => normalizePlan(initialPlan));
  const [planLoaded, setPlanLoaded] = useState(false);
  const [preview, setPreview] = useState(null);
  const [previewPage, setPreviewPage] = useState(0);
  const [matches, setMatches] = useState([]);
  const [loading, setLoading] = useState(false);
  const rebalanceGuardRef = useRef('');
  const [manualForm, setManualForm] = useState({
    homeTeamId: '',
    awayTeamId: '',
    round: 'League',
    groupName: '',
    scheduledAt: '',
    venue: '',
  });

  useEffect(() => {
    if (!tournamentId) return;
    let cancelled = false;
    setPlanLoaded(false);
    rebalanceGuardRef.current = '';

    if (canManage) {
      api
        .getFixturePlan(tournamentId)
        .then((p) => {
          if (cancelled) return;
          setPlan(normalizePlan(p, registeredTeams.length));
        })
        .catch((e) => notifyError(e))
        .finally(() => {
          if (!cancelled) setPlanLoaded(true);
        });
    } else {
      setPlan(normalizePlan(initialPlan, registeredTeams.length));
      setPlanLoaded(true);
    }

    api
      .tournamentMatches(tournamentId)
      .then((m) => {
        if (cancelled) return;
        setMatches(m);
        onMatchesChange?.(m);
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [tournamentId, canManage, initialPlan, registeredTeams.length]);

  const hasGroupStage =
    plan.format === 'GROUP_ROUND_ROBIN' || plan.format === 'GROUP_THEN_KNOCKOUT';

  async function syncTeams(teams) {
    if (onTeamsChange) {
      await Promise.resolve(onTeamsChange(teams));
    }
  }

  useEffect(() => {
    if (!canManage || !planLoaded || !tournamentId || !hasGroupStage || registeredTeams.length < 2) {
      return;
    }
    if (!planGroupCountNeedsClamp(registeredTeams.length, plan.groupCount || 0)) return;

    const max = maxAllowedGroups(registeredTeams.length);
    const guardKey = `clamp:${max}:${registeredTeams.length}`;
    if (rebalanceGuardRef.current === guardKey) return;
    rebalanceGuardRef.current = guardKey;

    let cancelled = false;
    api
      .updateGroupSettings(tournamentId, { groupCount: max, shuffle: true })
      .then(async (teams) => {
        if (cancelled) return;
        setPlan((prev) => normalizePlan({ ...prev, groupCount: max }, registeredTeams.length));
        await syncTeams(teams);
        info(`Group count reduced to ${max} — each group needs at least 2 teams.`);
      })
      .catch((e) => notifyError(e));

    return () => {
      cancelled = true;
    };
  }, [
    canManage,
    planLoaded,
    tournamentId,
    hasGroupStage,
    registeredTeams.length,
    plan.groupCount,
  ]);

  useEffect(() => {
    if (!canManage || !planLoaded || !tournamentId || !hasGroupStage || registeredTeams.length < 2) {
      return;
    }
    if (!groupsNeedRebalance(registeredTeams, plan.groupCount || 0)) return;

    const signature = registeredTeams
      .map((t) => `${t.teamId || t.id}:${t.groupName || 'A'}`)
      .sort()
      .join('|');
    const guardKey = `${plan.format}:${plan.groupCount || 0}:${signature}`;
    if (rebalanceGuardRef.current === guardKey) return;
    rebalanceGuardRef.current = guardKey;

    let cancelled = false;
    api
      .updateGroupSettings(tournamentId, { shuffle: true })
      .then(async (teams) => {
        if (!cancelled) await syncTeams(teams);
      })
      .catch((e) => notifyError(e));

    return () => {
      cancelled = true;
    };
  }, [
    canManage,
    planLoaded,
    tournamentId,
    hasGroupStage,
    registeredTeams,
    plan.groupCount,
    plan.format,
    onTeamsChange,
  ]);

  async function savePlan(nextPlan, options = {}) {
    if (!canManage) return;
    const body = normalizePlan(nextPlan, registeredTeams.length);
    await api.saveFixturePlan(tournamentId, body, options);
    setPlan(body);
    if (body.format === 'GROUP_ROUND_ROBIN' || body.format === 'GROUP_THEN_KNOCKOUT') {
      onTeamsChange?.();
    }
  }

  async function shuffleGroups() {
    if (!canManage || !tournamentId) return;
    setLoading(true);
    rebalanceGuardRef.current = `shuffle:${Date.now()}`;
    try {
      const teams = await api.updateGroupSettings(tournamentId, { shuffle: true });
      await syncTeams(teams);
      success('Groups shuffled. Adjust manually if needed.');
    } catch (e) {
      notifyError(e);
    } finally {
      setLoading(false);
    }
  }

  async function handleGroupCountChange(groupCount) {
    if (!canManage || !tournamentId) return;
    setPlan((prev) => ({ ...prev, groupCount }));
    setLoading(true);
    try {
      const teams = await api.updateGroupSettings(tournamentId, { groupCount, shuffle: true });
      await syncTeams(teams);
      const count = resolveGroupCount(registeredTeams.length, groupCount);
      success(`Teams split across ${count} group${count === 1 ? '' : 's'}.`);
    } catch (e) {
      notifyError(e);
    } finally {
      setLoading(false);
    }
  }

  async function handlePlanChange(field, value) {
    if (!canManage) return;
    const next = { ...plan, [field]: value };
    setPlan(next);
    try {
      await savePlan(next);
      if (
        field === 'format' &&
        (value === 'GROUP_ROUND_ROBIN' || value === 'GROUP_THEN_KNOCKOUT') &&
        registeredTeams.length >= 2
      ) {
        const teams = await api.updateGroupSettings(tournamentId, { shuffle: true });
        await syncTeams(teams);
      }
    } catch (e) {
      notifyError(e);
    }
  }

  async function loadPreview() {
    if (!canManage) return;
    setLoading(true);
    try {
      await savePlan(plan);
      const p = await api.previewFixtures(tournamentId);
      setPreviewPage(0);
      setPreview(p);
    } catch (e) {
      notifyError(e);
      setPreview(null);
    } finally {
      setLoading(false);
    }
  }

  async function generate(replaceExisting = false) {
    if (!canManage) return;
    if (hasGroupStage) {
      const thinGroups = activeGroups.filter(
        (g) => (groupedTeams[g]?.length || 0) < 2,
      );
      if (thinGroups.length > 0) {
        notifyError(`Each group needs at least 2 teams. Group${thinGroups.length > 1 ? 's' : ''} ${thinGroups.join(', ')} have fewer than 2 teams.`);
        return;
      }
    }
    setLoading(true);
    try {
      await savePlan(plan);
      if (plan.format === 'MANUAL') {
        info('Manual format: add matches using the form below.');
        return;
      }
      const list = await api.generateFixtures(tournamentId, {
        format: plan.format,
        replaceExisting,
      });
      setMatches(list);
      onMatchesChange?.(list);
      setPreview(null);
      success(replaceExisting ? 'Fixtures regenerated.' : 'Fixtures generated.');
    } catch (e) {
      notifyError(e);
    } finally {
      setLoading(false);
    }
  }

  async function generatePlayoffs() {
    if (!canManage) return;
    setLoading(true);
    try {
      await savePlan(plan);
      const list = await api.generatePlayoffs(tournamentId);
      setMatches(list);
      onMatchesChange?.(list);
      success('Playoffs generated.');
    } catch (e) {
      notifyError(e);
    } finally {
      setLoading(false);
    }
  }

  async function addManualMatch(e) {
    e.preventDefault();
    if (!canManage) return;
    setLoading(true);
    try {
      const body = {
        homeTeamId: Number(manualForm.homeTeamId),
        awayTeamId: Number(manualForm.awayTeamId),
        round: manualForm.round || 'League',
        groupName: manualForm.groupName || undefined,
        venue: manualForm.venue || undefined,
      };
      if (manualForm.scheduledAt) {
        body.scheduledAt = new Date(manualForm.scheduledAt).toISOString();
      }
      const created = await api.createTournamentMatch(tournamentId, body);
      const list = [...matches, created].sort((a, b) => a.matchNumber - b.matchNumber);
      setMatches(list);
      onMatchesChange?.(list);
      setManualForm((f) => ({ ...f, homeTeamId: '', awayTeamId: '' }));
      success('Match added.');
    } catch (err) {
      notifyError(err);
    } finally {
      setLoading(false);
    }
  }

  async function removeMatch(matchId) {
    if (!canManage) return;
    await confirm(
      {
        title: 'Delete scheduled match?',
        message: 'This match will be removed from the fixture list.',
        confirmLabel: 'Delete match',
      },
      async () => {
        await api.deleteTournamentMatch(tournamentId, matchId);
        const list = matches.filter((m) => m.id !== matchId);
        setMatches(list);
        onMatchesChange?.(list);
        success('Match removed.');
      }
    );
  }

  const maxGroups = maxAllowedGroups(registeredTeams.length);
  const groupOptions = selectableGroupCounts(registeredTeams.length);
  const maxAdvance = maxAdvancePerGroup(registeredTeams.length, plan.groupCount || 0);

  const activeGroups = useMemo(
    () => groupLabels(resolveGroupCount(registeredTeams.length, plan.groupCount || 0)),
    [registeredTeams.length, plan.groupCount]
  );

  const groupedTeams = useMemo(
    () => teamsByGroup(registeredTeams, activeGroups),
    [registeredTeams, activeGroups]
  );

  const previewPageData = preview
    ? paginateItems(preview.matches || [], previewPage, PREVIEW_PAGE_SIZE)
    : null;

  const formatMeta = FIXTURE_FORMATS.find((f) => f.id === plan.format);
  const hasPlayoffMatches = matches.some(
    (m) => m.round && !/^group/i.test(m.round) && m.round !== 'League'
  );
  const groupMatchesDone =
    matches.filter((m) => m.groupName && m.status !== 'COMPLETED').length === 0 &&
    matches.some((m) => m.groupName);

  const setupStep = (n, title) => (
    <h4 className="fixture-setup-step" style={{ marginTop: n > 1 ? '1.25rem' : 0 }}>
      Step {n} — {title}
    </h4>
  );

  const teamsReady = registeredTeams.length >= 2;
  const showGroups = hasGroupStage;
  const isManual = plan.format === 'MANUAL';
  const groupStepNum = 2;
  const generateStepNum = isManual ? 2 : 1 + (showGroups ? 1 : 0) + 1;

  const groupSection = showGroups && (
    <div className="card" style={{ marginTop: '1rem' }}>
      {setupStep(groupStepNum, 'Assign groups')}
      <div className="fixture-group-header">
        <div>
          <p className="field-hint" style={{ marginTop: 0 }}>
            Confirm team groups before generating fixtures. Shuffle for a random draw or use the
            dropdowns to move teams.
          </p>
        </div>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={!canManage || loading || !teamsReady}
          onClick={shuffleGroups}
        >
          Shuffle groups
        </button>
      </div>
      {!teamsReady ? (
        <p className="field-hint">
          Register at least 2 teams before assigning groups.
          {onGoToTeams ? (
            <>
              {' '}
              <button type="button" className="link-btn" onClick={onGoToTeams}>
                Go to Teams tab
              </button>
            </>
          ) : null}
        </p>
      ) : (
        <>
          <div className="form-row" style={{ marginTop: '0.75rem', marginBottom: '0.5rem' }}>
            <div className="field" style={{ maxWidth: '18rem' }}>
              <label>Number of groups</label>
              <select
                value={plan.groupCount || 0}
                disabled={!canManage || loading}
                onChange={(e) => handleGroupCountChange(Number(e.target.value) || 0)}
              >
                <option value={0}>
                  Auto ({resolveGroupCount(registeredTeams.length, 0)} groups)
                </option>
                {groupOptions.map((g) => (
                  <option key={g} value={g}>
                    {g} groups
                  </option>
                ))}
              </select>
              <p className="field-hint">
                Up to {maxGroups} group{maxGroups === 1 ? '' : 's'} with {registeredTeams.length}{' '}
                teams (minimum 2 teams per group).
              </p>
            </div>
          </div>
          <p className="field-hint">
            {registeredTeams.length} teams across {activeGroups.length} group
            {activeGroups.length === 1 ? '' : 's'} ({activeGroups.join(', ')}).
          </p>
          <div className="fixture-group-grid">
            {activeGroups.map((groupName) => (
              <div key={groupName} className="fixture-group-block card">
                <h5>
                  Group {groupName}{' '}
                  <span className="field-hint">({groupedTeams[groupName]?.length || 0})</span>
                </h5>
                {groupedTeams[groupName]?.length ? (
                  <div className="table-wrap">
                    <table>
                      <thead>
                        <tr>
                          <th>Team</th>
                          <th>Group</th>
                        </tr>
                      </thead>
                      <tbody>
                        {groupedTeams[groupName].map((t) => (
                          <tr key={t.teamId || t.id}>
                            <td>{t.name}</td>
                            <td>
                              <select
                                value={(t.groupName || groupName).toUpperCase()}
                                disabled={!canManage || loading}
                                onChange={async (e) => {
                                  try {
                                    await api.assignTeamGroup(
                                      tournamentId,
                                      t.teamId || t.id,
                                      e.target.value
                                    );
                                    await syncTeams();
                                  } catch (err) {
                                    notifyError(err);
                                  }
                                }}
                              >
                                {activeGroups.map((g) => (
                                  <option key={g} value={g}>
                                    Group {g}
                                  </option>
                                ))}
                              </select>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                ) : (
                  <p className="list-empty">No teams assigned.</p>
                )}
              </div>
            ))}
          </div>
          {plan.format === 'GROUP_THEN_KNOCKOUT' && (
            <div className="field" style={{ marginTop: '0.75rem' }}>
              <label>Teams advancing per group</label>
              <input
                type="number"
                min={1}
                max={maxAdvance}
                value={plan.advancePerGroup}
                disabled={!canManage || loading}
                onChange={(e) =>
                  handlePlanChange(
                    'advancePerGroup',
                    Math.min(maxAdvance, Math.max(1, Number(e.target.value) || 1))
                  )
                }
                style={{ maxWidth: '6rem' }}
              />
              <p className="field-hint">
                Top {maxAdvance} team{maxAdvance === 1 ? '' : 's'} per group can advance. After group
                matches finish, generate playoffs from standings.
              </p>
            </div>
          )}
        </>
      )}
    </div>
  );

  return (
    <div className="fixture-planner">
      {wizardMode && (
        <div
          className="card"
          style={{
            marginBottom: '1rem',
            background: matches.length > 0 ? 'var(--primary-soft)' : 'var(--bg-elevated)',
            borderColor: matches.length > 0 ? 'var(--primary)' : undefined,
          }}
        >
          {matches.length > 0 ? (
            <p style={{ margin: 0 }}>
              <strong>{matches.length} matches</strong> generated — you can publish the tournament
              now, or regenerate fixtures if needed.
            </p>
          ) : (
            <p style={{ margin: 0 }}>
              <strong>Action required:</strong> pick auto-generate or manual, choose a format
              {hasGroupStage ? ', assign groups,' : ''} then{' '}
              {isManual ? 'add matches below' : 'click Generate matchups'}.
            </p>
          )}
        </div>
      )}
      {!teamsReady && !wizardMode && (
        <div className="card" style={{ marginBottom: '1rem', borderColor: 'var(--warning, #c9a227)' }}>
          <p style={{ margin: 0 }}>
            <strong>Register teams first.</strong> Add at least 2 teams before generating fixtures.
            {onGoToTeams ? (
              <>
                {' '}
                <button type="button" className="link-btn" onClick={onGoToTeams}>
                  Go to Teams tab
                </button>
              </>
            ) : null}
          </p>
        </div>
      )}
      {!compact && !wizardMode && <h3>Fixtures setup</h3>}
      {!canManage && (
        <p className="field-hint" style={{ marginBottom: '1rem' }}>
          View-only — organization admins can change fixture format, groups, and scheduling.
        </p>
      )}
      <p className="field-hint" style={{ marginBottom: '1rem' }}>
        Pick <strong>Build fixtures manually</strong> to add each match with date & venue, or choose
        an auto-generate format to create who-plays-whom — then set timing on the{' '}
        <strong>Matches</strong> tab.
      </p>

      {setupStep(1, 'Choose approach & format')}
      <div className="fixture-format-grid">
        {FIXTURE_FORMATS.map((f) => (
          <button
            key={f.id}
            type="button"
            className={`fixture-format-card${plan.format === f.id ? ' active' : ''}`}
            disabled={!canManage || loading}
            onClick={() => handlePlanChange('format', f.id)}
          >
            <strong>{f.label}</strong>
            <span>{f.hint}</span>
          </button>
        ))}
      </div>

      {formatMeta && (
        <p className="field-hint" style={{ marginTop: '0.75rem' }}>
          {formatMeta.hint}
        </p>
      )}

      {matches.length > 0 && (
        <div
          className="card"
          style={{
            marginTop: '0.75rem',
            background: 'rgba(217, 119, 6, 0.07)',
            borderColor: 'var(--warning)',
          }}
        >
          <p style={{ margin: 0, fontSize: '0.88rem' }}>
            <strong>This tournament already has fixtures.</strong> Click{' '}
            <em>Regenerate all</em> below to replace all existing scheduled matches, or keep the
            current selection to preserve them.
          </p>
        </div>
      )}

      {groupSection}

      {plan.format === 'GROUP_THEN_KNOCKOUT' && matches.some((m) => m.groupName) && (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h4>Knockout playoffs</h4>
          <p className="field-hint">
            {groupMatchesDone
              ? 'Group stage complete — create the knockout bracket from final group standings.'
              : 'Finish group-stage matches first, then generate playoffs.'}
          </p>
          <button
            type="button"
            className="btn btn-primary btn-sm"
            disabled={!canManage || loading || !groupMatchesDone || hasPlayoffMatches}
            onClick={generatePlayoffs}
          >
            {hasPlayoffMatches ? 'Playoffs already generated' : 'Generate playoffs from groups'}
          </button>
        </div>
      )}

      {!isManual && setupStep(generateStepNum, 'Generate matchups')}
      <div className="form-actions" style={{ marginTop: !isManual ? '0.5rem' : 0 }}>
        {!isManual && (
          <>
            {!wizardMode && (
              <button type="button" className="btn btn-secondary" disabled={!canManage || loading} onClick={loadPreview}>
                Preview matchups
              </button>
            )}
            <button
              type="button"
              className="btn btn-primary"
              disabled={!canManage || loading || !teamsReady}
              onClick={() => generate(false)}
            >
              {wizardMode && matches.length === 0 ? 'Generate matchups (required)' : 'Generate matchups'}
            </button>
            {!teamsReady && (
              <span className="field-hint">
                Need at least 2 registered teams.
                {onGoToTeams && !wizardMode ? (
                  <>
                    {' '}
                    <button type="button" className="link-btn" onClick={onGoToTeams}>
                      Add teams
                    </button>
                  </>
                ) : null}
              </span>
            )}
            {matches.length > 0 && (
              <button
                type="button"
                className="btn btn-secondary"
                disabled={!canManage || loading}
                onClick={() =>
                  confirm(
                    {
                      title: 'Regenerate all fixtures?',
                      message:
                        'All scheduled fixtures will be replaced. Live or completed matches block this action.',
                      confirmLabel: 'Regenerate all',
                    },
                    () => generate(true)
                  )
                }
              >
                Regenerate all
              </button>
            )}
          </>
        )}
      </div>

      {plan.format === 'KNOCKOUT' && !preview && matches.length === 0 && teamsReady && (
        <div className="card" style={{ marginTop: '1rem', background: 'var(--primary-soft)', borderColor: 'var(--primary)' }}>
          <h4 style={{ marginTop: 0 }}>Knockout bracket preview</h4>
          <p className="field-hint" style={{ marginTop: 0 }}>
            With <strong>{registeredTeams.length}</strong> teams, the bracket will have:
          </p>
          <ul style={{ margin: '0.25rem 0 0', paddingLeft: '1.2rem', fontSize: '0.88rem', color: 'var(--text-muted)' }}>
            {(() => {
              const n = registeredTeams.length;
              const rounds = [];
              let r = n;
              const roundNames = ['Round of ' + n, 'Quarter-finals', 'Semi-finals', 'Final'];
              let ri = 0;
              while (r > 1) {
                const matches = Math.ceil(r / 2);
                const label = r === 2 ? 'Final' : r === 4 ? 'Semi-finals' : r === 8 ? 'Quarter-finals' : `Round of ${r}`;
                rounds.push(<li key={r}>{label} — {matches} match{matches !== 1 ? 'es' : ''}{r > n ? '' : r < n ? ' (with BYEs for seeded teams)' : ''}</li>);
                r = Math.ceil(r / 2);
              }
              return rounds;
            })()}
          </ul>
          <p className="field-hint" style={{ marginTop: '0.5rem', marginBottom: 0 }}>
            Click <strong>Generate matchups</strong> to create the bracket. BYE slots advance automatically.
          </p>
        </div>
      )}

      {preview && (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h4>Preview — {preview.matchCount > 0 ? `${preview.matchCount} matches` : 'Knockout bracket (generated on confirm)'}</h4>
          <p className="field-hint" style={{ marginTop: 0 }}>
            Matchups only — date, time & venue are set later on the Matches tab.
          </p>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>#</th>
                  <th>Match</th>
                  <th>Round</th>
                  <th>When</th>
                </tr>
              </thead>
              <tbody>
                {previewPageData.items.map((m) => (
                  <tr key={`${m.homeTeamId}-${m.awayTeamId}-${m.matchNumber}`}>
                    <td>{m.matchNumber}</td>
                    <td>
                      {m.homeTeamName} vs {m.awayTeamName}
                    </td>
                    <td>{m.groupName ? `Group ${m.groupName}` : m.round}</td>
                    <td>{previewWhenLabel(m.scheduledAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination
            page={previewPageData.page}
            totalPages={previewPageData.totalPages}
            total={preview.matchCount}
            onPageChange={setPreviewPage}
          />
        </div>
      )}

      {plan.format === 'MANUAL' && setupStep(2, 'Add matches manually')}
      {plan.format === 'MANUAL' && (
      <div className="card" style={{ marginTop: '0.5rem' }}>
        <form onSubmit={addManualMatch}>
          <div className="form-row">
            <div className="field">
              <label>Home team</label>
              <select
                value={manualForm.homeTeamId}
                onChange={(e) => setManualForm({ ...manualForm, homeTeamId: e.target.value })}
                required
              >
                <option value="">Select…</option>
                {registeredTeams
                  .filter((t) => String(t.teamId || t.id) !== String(manualForm.awayTeamId))
                  .map((t) => (
                    <option key={t.teamId || t.id} value={t.teamId || t.id}>
                      {t.name}
                    </option>
                  ))}
              </select>
            </div>
            <div className="field">
              <label>Away team</label>
              <select
                value={manualForm.awayTeamId}
                onChange={(e) => setManualForm({ ...manualForm, awayTeamId: e.target.value })}
                required
              >
                <option value="">Select…</option>
                {registeredTeams
                  .filter((t) => String(t.teamId || t.id) !== String(manualForm.homeTeamId))
                  .map((t) => (
                    <option key={t.teamId || t.id} value={t.teamId || t.id}>
                      {t.name}
                    </option>
                  ))}
              </select>
            </div>
          </div>
          <div className="form-row">
            <div className="field">
              <label>Round</label>
              <input
                value={manualForm.round}
                onChange={(e) => setManualForm({ ...manualForm, round: e.target.value })}
                placeholder="League, Semi-final, Final…"
              />
            </div>
            <div className="field">
              <label>Group (optional)</label>
              <input
                value={manualForm.groupName}
                onChange={(e) => setManualForm({ ...manualForm, groupName: e.target.value })}
                placeholder="A, B…"
              />
            </div>
          </div>
          <div className="form-row">
            <div className="field">
              <label>Date & time</label>
              <input
                type="datetime-local"
                value={manualForm.scheduledAt}
                onChange={(e) => setManualForm({ ...manualForm, scheduledAt: e.target.value })}
              />
            </div>
            <div className="field">
              <label>Ground / venue</label>
              <input
                value={manualForm.venue}
                onChange={(e) => setManualForm({ ...manualForm, venue: e.target.value })}
                placeholder="e.g. College Ground A"
              />
            </div>
          </div>
          <button type="submit" className="btn btn-primary btn-sm" disabled={loading}>
            Add match
          </button>
        </form>
      </div>
      )}

      {matches.length > 0 && (
        <div className="card" style={{ marginTop: '1rem' }}>
          <h4>Current fixtures ({matches.length})</h4>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>#</th>
                  <th>Match</th>
                  <th>Status</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {matches.map((m, idx) => (
                  <tr key={m.id}>
                    <td>{idx + 1}</td>
                    <td>
                      {m.homeTeamName} vs {m.awayTeamName}
                      <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
                        {m.round}
                        {m.groupName ? ` · Group ${m.groupName}` : ''}
                        {m.scheduledAt && formatMatchWhen(m.scheduledAt)
                          ? ` · ${formatMatchWhen(m.scheduledAt)}`
                          : ' · TBD'}
                        {m.venue && ` · ${m.venue}`}
                      </div>
                    </td>
                    <td>{m.status}</td>
                    <td className="table-actions">
                      {m.status === 'SCHEDULED' && (
                        <IconActionButton
                          action="delete"
                          label={`Remove match ${idx + 1}`}
                          danger
                          onClick={() => removeMatch(m.id)}
                        />
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
      {ConfirmDialogPortal}
    </div>
  );
}
