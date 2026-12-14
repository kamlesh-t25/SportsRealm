export const SCORER_ACCESS_DENIED_CODE = 'SCORER_ACCESS_DENIED';

export function isScorerAccessDenied(err) {
  if (!err || err.status !== 403) return false;
  if (err.code === SCORER_ACCESS_DENIED_CODE) return true;
  const msg = (err.message || '').toLowerCase();
  return msg.includes('not assigned as scorer') || msg.includes('scorer access');
}
