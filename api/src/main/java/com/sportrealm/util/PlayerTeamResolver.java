package com.sportrealm.util;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.dto.PlayerResponse;
import com.sportrealm.service.PlayerService;
import com.sportrealm.service.PlayingXiService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Resolves which team a player belonged to for a given match. */
public final class PlayerTeamResolver {

  private PlayerTeamResolver() {}

  public static Map<Long, Long> playerTeamMap(
      MatchEntity match,
      TeamEntity home,
      TeamEntity away,
      PlayingXiService playingXiService,
      PlayerService playerService) {
    Map<Long, Long> fromLineup = new LinkedHashMap<>();
    if (home.getId() != null) {
      for (PlayerResponse player : playerService.lineupFromTeamMembers(home.getId())) {
        fromLineup.put(player.id(), home.getId());
      }
    }
    if (away.getId() != null) {
      for (PlayerResponse player : playerService.lineupFromTeamMembers(away.getId())) {
        fromLineup.put(player.id(), away.getId());
      }
    }

    Map<Long, Long> fromSquad = playerService.tournamentSquadTeamMap(match.getTournamentId());

    Map<Long, Long> fromXi = new LinkedHashMap<>();
    if (match.getId() != null && home.getId() != null) {
      for (Long playerId : playingXiService.playerIdsForTeam(match.getId(), home.getId())) {
        fromXi.put(playerId, home.getId());
      }
    }
    if (match.getId() != null && away.getId() != null) {
      for (Long playerId : playingXiService.playerIdsForTeam(match.getId(), away.getId())) {
        fromXi.put(playerId, away.getId());
      }
    }

    Map<Long, Long> merged = new LinkedHashMap<>(fromLineup);
    fromSquad.forEach(merged::putIfAbsent);
    fromXi.forEach(merged::put);
    return merged;
  }

  public static Set<Long> playingXiPlayerIds(
      MatchEntity match, PlayingXiService playingXiService) {
    if (match.getId() == null) {
      return Set.of();
    }
    List<Long> home =
        match.getHomeTeamId() != null
            ? playingXiService.playerIdsForTeam(match.getId(), match.getHomeTeamId())
            : List.of();
    List<Long> away =
        match.getAwayTeamId() != null
            ? playingXiService.playerIdsForTeam(match.getId(), match.getAwayTeamId())
            : List.of();
    if (home.isEmpty() && away.isEmpty()) {
      return Set.of();
    }
    return Stream.concat(home.stream(), away.stream()).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
  }
}
