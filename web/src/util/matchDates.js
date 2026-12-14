export function formatMatchWhen(scheduledAt) {
  if (!scheduledAt) return null;
  const d = new Date(scheduledAt);
  if (Number.isNaN(d.getTime()) || d.getFullYear() < 2000) return null;
  return d.toLocaleString();
}

export function isMatchScheduled(match) {
  if (!match) return false;
  return !!formatMatchWhen(match.scheduledAt) || !!(match.venue && match.venue.trim());
}
