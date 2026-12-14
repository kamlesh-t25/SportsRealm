/** Validate innings / super-over opener picks before calling the API. */
export function validateInningsOpeners(strikerId, nonStrikerId, bowlerId) {
  if (!strikerId || !nonStrikerId || !bowlerId) {
    return 'Select striker, non-striker, and opening bowler before starting the innings.';
  }
  if (String(strikerId) === String(nonStrikerId)) {
    return 'Striker and non-striker must be different players.';
  }
  if (String(bowlerId) === String(strikerId) || String(bowlerId) === String(nonStrikerId)) {
    return 'Opening bowler must be from the fielding team, not a batter at the crease.';
  }
  return null;
}

export function resolveSquadPlayer(squad, playerId, roleLabel) {
  const player = squad.find((p) => String(p.id) === String(playerId));
  if (!player) {
    return { error: `Select a valid ${roleLabel} from the list.` };
  }
  return { player };
}
