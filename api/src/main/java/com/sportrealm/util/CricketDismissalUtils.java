package com.sportrealm.util;

import com.sportrealm.sport.cricket.CricketMatchState.PlayerInningsStats;
import java.util.function.BiFunction;

/** Standard cricket scorecard dismissal text, e.g. {@code c S. Gill b M. Siraj}. */
public final class CricketDismissalUtils {

  @FunctionalInterface
  public interface NameResolver extends BiFunction<Long, String, String> {}

  private CricketDismissalUtils() {}

  public static String formatDismissal(PlayerInningsStats stats) {
    return formatDismissal(stats, null);
  }

  public static String formatDismissal(PlayerInningsStats stats, NameResolver nameResolver) {
    if (stats == null || !stats.isOut()) {
      return stats != null && stats.getBalls() > 0 ? "not out" : "";
    }
    if (stats.isRetiredHurt()) {
      return "retired hurt";
    }

    String wicketType = stats.getWicketType() != null ? stats.getWicketType() : "OUT";
    String bowler = personLabel(stats.getDismissalBowlerId(), stats.getDismissalBowlerName(), nameResolver);
    String fielder = personLabel(stats.getDismissalFielderId(), stats.getDismissalFielderName(), nameResolver);

    return switch (wicketType) {
      case "BOWLED" -> bowler.isEmpty() ? "bowled" : "b " + bowler;
      case "LBW" -> bowler.isEmpty() ? "lbw" : "lbw b " + bowler;
      case "HIT_WICKET" -> bowler.isEmpty() ? "hit wicket" : "hit wicket b " + bowler;
      case "CAUGHT", "CAUGHT_BOWLED" -> formatCaught(wicketType, stats, fielder, bowler);
      case "STUMPED" -> formatStumped(fielder, bowler);
      case "RUN_OUT" -> fielder.isEmpty() ? "run out" : "run out (" + fielder + ")";
      case "OBSTRUCTING_THE_FIELD" -> "obstructing the field";
      case "RETIRED_OUT" -> "retired out";
      default -> "out";
    };
  }

  private static String formatCaught(
      String wicketType, PlayerInningsStats stats, String fielder, String bowler) {
    if (isCaughtAndBowled(wicketType, stats, fielder, bowler)) {
      return bowler.isEmpty() ? "c & b" : "c & b " + bowler;
    }
    if (!fielder.isEmpty() && !bowler.isEmpty()) {
      return "c " + fielder + " b " + bowler;
    }
    if (!bowler.isEmpty()) {
      return "c b " + bowler;
    }
    if (!fielder.isEmpty()) {
      return "c " + fielder;
    }
    return "caught";
  }

  private static boolean isCaughtAndBowled(
      String wicketType, PlayerInningsStats stats, String fielder, String bowler) {
    if ("CAUGHT_BOWLED".equals(wicketType)) {
      return true;
    }
    if (stats.getDismissalFielderId() != null
        && stats.getDismissalBowlerId() != null
        && stats.getDismissalFielderId().equals(stats.getDismissalBowlerId())) {
      return true;
    }
    return !fielder.isEmpty() && !bowler.isEmpty() && fielder.equals(bowler);
  }

  private static String formatStumped(String keeper, String bowler) {
    if (!keeper.isEmpty() && !bowler.isEmpty()) {
      return "st " + keeper + " b " + bowler;
    }
    if (!bowler.isEmpty()) {
      return "st b " + bowler;
    }
    if (!keeper.isEmpty()) {
      return "st " + keeper;
    }
    return "stumped";
  }

  private static String personLabel(Long playerId, String storedName, NameResolver nameResolver) {
    String name = storedName;
    if ((name == null || name.isBlank()) && nameResolver != null && playerId != null) {
      name = nameResolver.apply(playerId, storedName);
    }
    if (name == null || name.isBlank()) {
      return "";
    }
    return CricketNameUtils.shortName(name);
  }
}
