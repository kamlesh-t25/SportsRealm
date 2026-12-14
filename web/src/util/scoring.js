/** Which team bats in innings 1 given toss. */
export function innings1BattingTeamId(match, tossWinner, tossElected) {
  if (!match || !tossWinner) return null;
  const tw = Number(tossWinner);
  if (tw === Number(match.homeTeamId)) {
    return tossElected === 'BAT' ? match.homeTeamId : match.awayTeamId;
  }
  return tossElected === 'BAT' ? match.awayTeamId : match.homeTeamId;
}

/** Which team bats in the given innings phase (1 or 2). */
export function inningsBattingTeamId(match, tossWinner, tossElected, phase) {
  const inn1 = innings1BattingTeamId(match, tossWinner, tossElected);
  if (!inn1) return null;
  if (phase === 'innings2') {
    return Number(inn1) === Number(match.homeTeamId) ? match.awayTeamId : match.homeTeamId;
  }
  return inn1;
}

/** Batting/bowling team ids for innings setup or live scoring. */
export function resolveInningsTeamIds(match, { phase, tossWinner, tossElected, state } = {}) {
  if (!match) return { battingTeamId: null, bowlingTeamId: null };

  const setupPhase = phase === 'innings1' || phase === 'innings2';
  let battingTeamId = null;

  if (setupPhase) {
    battingTeamId = inningsBattingTeamId(match, tossWinner, tossElected, phase);
    if (!battingTeamId && phase === 'innings2' && state?.innings1BattingTeamId) {
      battingTeamId =
        Number(state.innings1BattingTeamId) === Number(match.homeTeamId)
          ? match.awayTeamId
          : match.homeTeamId;
    }
  } else if (state?.status === 'INNINGS_BREAK' && state.innings1BattingTeamId) {
    battingTeamId =
      Number(state.innings1BattingTeamId) === Number(match.homeTeamId)
        ? match.awayTeamId
        : match.homeTeamId;
  } else if (state?.mainInnings2BattingTeamId && state.innings >= 2) {
    battingTeamId = state.mainInnings2BattingTeamId;
  } else if (state?.battingTeamId) {
    battingTeamId = state.battingTeamId;
  }

  const bowlingTeamId =
    battingTeamId == null
      ? null
      : Number(battingTeamId) === Number(match.homeTeamId)
        ? match.awayTeamId
        : match.homeTeamId;

  return { battingTeamId, bowlingTeamId };
}

/** True when a legal delivery finished the current over (6th ball). */
export function isOverCompleted(prev, next) {
  if (!prev || !next) return false;
  const prevBallCount = prev.overs * 6 + prev.balls;
  const nextBallCount = next.overs * 6 + next.balls;
  return next.balls === 0 && nextBallCount === prevBallCount + 1;
}

export { shouldCelebrateBall } from './celebrations.js';

/** True when the previous over just finished and a new bowler must be selected. */
export function needsNextBowlerSelection(state, selectedBowlerId) {
  if (!state || state.superOverActive) return false;
  if (state.status !== 'LIVE') return false;
  if (state.balls !== 0) return false;
  if (!state.lastCompletedOverBowlerId) return false;
  const active = Number(selectedBowlerId ?? state.bowlerId);
  return active === Number(state.lastCompletedOverBowlerId);
}

export function lastOverBowlerId(state) {
  if (!state?.lastCompletedOverBowlerId) return null;
  return Number(state.lastCompletedOverBowlerId);
}

export function playerInningsStats(state, playerId) {
  if (!state?.playerStats || playerId == null) return null;
  return state.playerStats[playerId] ?? state.playerStats[String(playerId)] ?? null;
}

/** Batters who can come in — includes retired-hurt players returning later. */
export function availableReplacementBatsmen(state, squad, playingXiIds = null) {
  if (!state || !squad?.length) return [];
  const xiSet =
    playingXiIds?.length > 0 ? new Set(playingXiIds.map((id) => Number(id))) : null;
  return squad
    .filter((p) => {
      if (Number(p.id) === Number(state.strikerId) || Number(p.id) === Number(state.nonStrikerId)) {
        return false;
      }
      const stats = playerInningsStats(state, p.id);
      if (stats?.retiredHurt && stats?.out) return true;
      return !(stats?.out === true);
    })
    .map((p) => {
      const stats = playerInningsStats(state, p.id);
      const returning = Boolean(stats?.retiredHurt && stats?.out);
      const substitute = xiSet ? !xiSet.has(Number(p.id)) : false;
      return { ...p, returning, substitute };
    });
}

/** Players from squad who are in the confirmed playing XI for a team. */
export function filterPlayingXiSquad(squad, playingXiIds) {
  if (!squad?.length) return [];
  if (!playingXiIds?.length) return [];
  const ids = new Set(playingXiIds.map((id) => Number(id)));
  return squad.filter((p) => ids.has(Number(p.id)));
}

export function nextOverBowlerExcludeIds(state) {
  const blocked = lastOverBowlerId(state);
  if (blocked != null) return [blocked];
  if (state?.balls === 0 && state?.bowlerId) return [Number(state.bowlerId)];
  return [];
}
