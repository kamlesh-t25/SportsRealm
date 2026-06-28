package com.sportrealm.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sportrealm.dto.MatchMvpRow;
import java.util.List;
import org.junit.jupiter.api.Test;

class MatchMotmResolverTest {

  private static MatchMvpRow row(
      long playerId, long teamId, int mvpPoints, boolean winningTeam) {
    return new MatchMvpRow(
        0,
        playerId,
        "P" + playerId,
        "P" + playerId,
        teamId,
        "Team " + teamId,
        "T" + teamId,
        mvpPoints,
        0,
        0,
        0,
        0,
        winningTeam);
  }

  @Test
  void tiedMatchPicksHighestMvpOverall() {
    List<MatchMvpRow> ranked =
        List.of(
            row(2L, 20L, 120, false),
            row(3L, 10L, 90, false),
            row(1L, 10L, 80, false));

    assertEquals(
        2L,
        MatchMotmResolver.resolvePlayerId(ranked, "TIE", null).orElseThrow());
  }

  @Test
  void winPicksHighestMvpOnWinningTeam() {
    List<MatchMvpRow> ranked =
        List.of(
            row(1L, 10L, 150, true),
            row(2L, 20L, 200, false),
            row(3L, 10L, 100, true));

    assertEquals(
        1L,
        MatchMotmResolver.resolvePlayerId(ranked, "WIN_RUNS", 10L).orElseThrow());
  }

  @Test
  void emptyRankedReturnsEmpty() {
    assertTrue(MatchMotmResolver.resolvePlayerId(List.of(), "WIN_RUNS", 10L).isEmpty());
  }
}
