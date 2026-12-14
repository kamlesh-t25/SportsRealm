export const MAX_GROUPS_CAP = 4;
export const MIN_TEAMS_PER_GROUP = 2;

/** Max groups allowed — each group needs at least two teams for round robin. */
export function maxAllowedGroups(teamCount) {
  if (teamCount < MIN_TEAMS_PER_GROUP) return 1;
  return Math.min(MAX_GROUPS_CAP, Math.floor(teamCount / MIN_TEAMS_PER_GROUP));
}

/** @deprecated use maxAllowedGroups */
export function maxSelectableGroups(teamCount) {
  return maxAllowedGroups(teamCount);
}

export function idealGroupCount(teamCount) {
  if (teamCount < 4) return 1;
  if (teamCount <= 8) return 2;
  if (teamCount <= 12) return 3;
  return MAX_GROUPS_CAP;
}

export function resolveGroupCount(teamCount, configured = 0) {
  if (teamCount < MIN_TEAMS_PER_GROUP) return 1;
  const maxAllowed = maxAllowedGroups(teamCount);
  if (!configured || configured <= 0) {
    return Math.min(idealGroupCount(teamCount), maxAllowed);
  }
  return Math.min(Math.max(1, configured), maxAllowed);
}

export function minTeamsPerGroup(teamCount, groupCount) {
  const groups = resolveGroupCount(teamCount, groupCount);
  if (groups < 1) return teamCount;
  return Math.floor(teamCount / groups);
}

export function maxAdvancePerGroup(teamCount, groupCount) {
  return Math.max(1, minTeamsPerGroup(teamCount, groupCount));
}

export function isConfiguredGroupCountValid(teamCount, configured) {
  if (!configured || configured <= 0) return true;
  return configured >= 1 && configured <= maxAllowedGroups(teamCount);
}

export function selectableGroupCounts(teamCount) {
  const max = maxAllowedGroups(teamCount);
  const options = [];
  for (let g = 2; g <= max; g += 1) {
    options.push(g);
  }
  return options;
}

export function groupLabels(count) {
  return ['A', 'B', 'C', 'D'].slice(0, Math.max(1, count));
}

export function groupsNeedRebalance(teams, configured = 0) {
  if (!teams || teams.length < MIN_TEAMS_PER_GROUP) return false;
  const target = resolveGroupCount(teams.length, configured);
  if (target <= 1) return false;
  const distinct = new Set(teams.map((t) => (t.groupName || 'A').toUpperCase())).size;
  return distinct < target;
}

export function planGroupCountNeedsClamp(teamCount, configured = 0) {
  if (!configured || configured <= 0) return false;
  return configured > maxAllowedGroups(teamCount);
}

export function teamsByGroup(teams, activeGroups) {
  const buckets = Object.fromEntries(activeGroups.map((g) => [g, []]));
  for (const team of teams) {
    const g = (team.groupName || 'A').toUpperCase();
    if (buckets[g]) {
      buckets[g].push(team);
    } else {
      buckets[activeGroups[0]]?.push(team);
    }
  }
  for (const g of activeGroups) {
    buckets[g].sort((a, b) => (a.name || '').localeCompare(b.name || ''));
  }
  return buckets;
}
