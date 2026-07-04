/** Monotonic index for comparing how far a live innings has progressed. */
export function liveStateProgressIndex(state) {
  if (!state) return -1;
  const innings = state.innings || 0;
  const inn1Balls = (state.innings1Overs || 0) * 6 + (state.innings1Balls || 0);
  const currentBalls = (state.overs || 0) * 6 + (state.balls || 0);
  if (innings <= 1) {
    return inn1Balls + currentBalls;
  }
  return 100000 + inn1Balls + currentBalls;
}

/** Keep the more advanced snapshot when REST and WebSocket race. */
export function pickNewerLiveState(current, incoming) {
  if (!incoming) return current ?? null;
  if (!current) return incoming;
  return liveStateProgressIndex(incoming) >= liveStateProgressIndex(current)
    ? incoming
    : current;
}
