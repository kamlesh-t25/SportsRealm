/** Match MVP points — mirrors backend MatchMvpCalculator. */

function participated(stats) {
  if (!stats) return false;
  return stats.balls > 0 || stats.ballsBowled > 0 || stats.wickets > 0 || stats.out;
}

export function mvpPointsFromStats(stats) {
  if (!stats) return 0;
  const runs = stats.runs || 0;
  const balls = stats.balls || 0;
  const wickets = stats.wickets || 0;
  const ballsBowled = stats.ballsBowled || 0;
  const conceded = stats.runsConceded || 0;

  let points = runs;
  points += wickets * 25;

  if (balls >= 10 && runs > 0) {
    const strikeRate = (runs / balls) * 100;
    if (strikeRate >= 150) points += Math.floor(runs * 0.15);
    else if (strikeRate >= 130) points += Math.floor(runs * 0.05);
  }

  if (ballsBowled >= 12 && wickets > 0) {
    const economy = (conceded / ballsBowled) * 6;
    if (economy <= 7) points += wickets * 10;
    else if (economy <= 8) points += wickets * 5;
  }

  return points;
}

export function buildMatchMvp(state, match, homeSquad = [], awaySquad = []) {
  if (!state?.playerStats || !match) return [];

  const homeIds = new Set(homeSquad.map((p) => Number(p.id)));
  const awayIds = new Set(awaySquad.map((p) => Number(p.id)));
  const winnerTeamId = state.winnerTeamId ?? match.winnerTeamId ?? null;
  const statsMap = state.playerStats;

  const rows = [];
  for (const [rawId, stats] of Object.entries(statsMap)) {
    const playerId = Number(rawId);
    if (!participated(stats)) continue;
    const points = mvpPointsFromStats(stats);
    if (points <= 0) continue;

    let teamId = null;
    let teamName = null;
    if (homeIds.has(playerId)) {
      teamId = match.homeTeamId;
      teamName = match.homeTeamName;
    } else if (awayIds.has(playerId)) {
      teamId = match.awayTeamId;
      teamName = match.awayTeamName;
    }
    if (!teamId) continue;

    const squad = homeIds.has(playerId) ? homeSquad : awaySquad;
    const squadPlayer = squad.find((p) => Number(p.id) === playerId);
    const name = stats.name || squadPlayer?.name || `Player ${playerId}`;

    rows.push({
      playerId,
      playerName: name,
      teamId,
      teamName,
      mvpPoints: points,
      runs: stats.runs || 0,
      balls: stats.balls || 0,
      wickets: stats.wickets || 0,
      ballsBowled: stats.ballsBowled || 0,
      winningTeam: winnerTeamId != null && Number(winnerTeamId) === Number(teamId),
    });
  }

  rows.sort(
    (a, b) =>
      b.mvpPoints - a.mvpPoints
      || b.runs - a.runs
      || b.wickets - a.wickets
  );

  return rows.map((row, index) => ({ ...row, rank: index + 1 }));
}

export function topWinningTeamMvp(rows) {
  return rows.find((row) => row.winningTeam) || null;
}
