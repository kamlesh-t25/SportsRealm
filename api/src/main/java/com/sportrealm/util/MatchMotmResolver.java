package com.sportrealm.util;

import com.sportrealm.dto.MatchMvpRow;
import java.util.List;
import java.util.Optional;

/** Picks player of the match from ranked MVP rows based on match result. */
public final class MatchMotmResolver {

  private MatchMotmResolver() {}

  /**
   * Tied match: highest MVP points overall. Otherwise: highest MVP points on the winning team.
   */
  public static Optional<Long> resolvePlayerId(
      List<MatchMvpRow> ranked, String resultType, Long winnerTeamId) {
    if (ranked == null || ranked.isEmpty()) {
      return Optional.empty();
    }
    if ("TIE".equals(resultType)) {
      return Optional.of(ranked.get(0).playerId());
    }
    if (winnerTeamId != null) {
      return ranked.stream()
          .filter(row -> winnerTeamId.equals(row.teamId()))
          .findFirst()
          .map(MatchMvpRow::playerId);
    }
    return Optional.of(ranked.get(0).playerId());
  }
}
