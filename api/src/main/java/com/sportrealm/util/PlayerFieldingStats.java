package com.sportrealm.util;

import com.sportrealm.sport.cricket.CricketMatchState;
import java.util.HashMap;
import java.util.Map;

/** Fielding contributions credited from dismissal events in a match state. */
public final class PlayerFieldingStats {

  public record Credits(int catches, int stumpings, int runOuts) {
    public static final Credits ZERO = new Credits(0, 0, 0);
  }

  private PlayerFieldingStats() {}

  public static Map<Long, Credits> fromMatchState(CricketMatchState state) {
    Map<Long, Integer> catches = new HashMap<>();
    Map<Long, Integer> stumpings = new HashMap<>();
    Map<Long, Integer> runOuts = new HashMap<>();
    if (state == null || state.getPlayerStats() == null) {
      return Map.of();
    }
    for (CricketMatchState.PlayerInningsStats stats : state.getPlayerStats().values()) {
      if (!stats.isOut() || stats.getWicketType() == null) {
        continue;
      }
      Long fielderId = stats.getDismissalFielderId();
      if (fielderId == null) {
        continue;
      }
      switch (stats.getWicketType()) {
        case "CAUGHT" -> catches.merge(fielderId, 1, Integer::sum);
        case "STUMPED" -> stumpings.merge(fielderId, 1, Integer::sum);
        case "RUN_OUT" -> runOuts.merge(fielderId, 1, Integer::sum);
        default -> {}
      }
    }
    Map<Long, Credits> result = new HashMap<>();
    for (Long playerId : unionKeys(catches, stumpings, runOuts)) {
      result.put(
          playerId,
          new Credits(
              catches.getOrDefault(playerId, 0),
              stumpings.getOrDefault(playerId, 0),
              runOuts.getOrDefault(playerId, 0)));
    }
    return result;
  }

  private static Iterable<Long> unionKeys(Map<Long, ?>... maps) {
    java.util.Set<Long> keys = new java.util.HashSet<>();
    for (Map<Long, ?> map : maps) {
      keys.addAll(map.keySet());
    }
    return keys;
  }
}
