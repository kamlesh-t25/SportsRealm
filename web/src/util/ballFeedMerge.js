/**
 * Merge paginated over blocks by over number (incoming wins on conflict).
 */
export function mergeOversByNumber(existing, incoming) {
  const byNumber = new Map();
  for (const over of existing || []) {
    byNumber.set(over.overNumber, over);
  }
  for (const over of incoming || []) {
    byNumber.set(over.overNumber, over);
  }
  return [...byNumber.values()].sort((a, b) => a.overNumber - b.overNumber);
}

/**
 * Merge a live WebSocket ball into the paginated over window.
 * Returns null when the event should not mutate local state (wrong innings, duplicate, etc.).
 */
export function appendBallFromWsEvent(
  overs,
  feedMeta,
  event,
  viewingInnings,
  pageSize,
  lastProcessedSequence = 0
) {
  if (!event?.ball || event.innings !== viewingInnings) {
    return null;
  }

  const ball = normalizeBall(event.ball);
  const seq = ball.sequenceNum;
  if (!seq || seq <= lastProcessedSequence) {
    return null;
  }

  if (overs.some((over) => over.balls.some((b) => b.sequenceNum === seq))) {
    return null;
  }

  const overNumber = event.overNumber;
  if (!overNumber) {
    return null;
  }

  let nextOvers = overs.map((over) => ({
    ...over,
    balls: [...over.balls],
  }));

  let over = nextOvers.find((o) => o.overNumber === overNumber);
  if (!over) {
    over = { overNumber, runsInOver: 0, balls: [] };
    nextOvers.push(over);
    nextOvers.sort((a, b) => a.overNumber - b.overNumber);
  }

  over.balls.push(ball);
  over.runsInOver = over.balls.reduce((sum, b) => sum + (b.totalRuns || 0), 0);

  const totalOvers = Math.max(feedMeta?.totalOvers || 0, overNumber);
  const totalPages = totalOvers === 0 ? 0 : Math.ceil(totalOvers / pageSize);
  const hasMoreBefore = (feedMeta?.hasMoreBefore ?? false) || totalOvers > pageSize;

  if (nextOvers.length > pageSize && !feedMeta?.hasMoreBefore) {
    nextOvers = nextOvers.slice(-pageSize);
  }

  const nextMeta = {
    ...(feedMeta || {}),
    innings: viewingInnings,
    latestSequence: seq,
    totalOvers,
    totalPages,
    page: totalPages === 0 ? 0 : totalPages - 1,
    hasMoreBefore,
  };

  return { overs: nextOvers, feedMeta: nextMeta };
}

function normalizeBall(raw) {
  return {
    label: raw.label,
    variant: raw.variant,
    runsOffBat: raw.runsOffBat ?? 0,
    extraRuns: raw.extraRuns ?? 0,
    totalRuns: raw.totalRuns ?? 0,
    extraType: raw.extraType || 'NONE',
    wicket: Boolean(raw.wicket),
    legalDelivery: raw.legalDelivery !== false,
    sequenceNum: raw.sequenceNum,
  };
}
