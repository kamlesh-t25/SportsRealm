/** Read-only match scorecard URL (public match centre). */
export function viewScorePath(matchId) {
  return `/matches/${matchId}?view=centre&tab=scorecard`;
}

export function isMatchScoreLocked(status) {
  return status === 'COMPLETED' || status === 'RESULT_PENDING' || status === 'STOPPED';
}
