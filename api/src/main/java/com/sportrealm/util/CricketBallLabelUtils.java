package com.sportrealm.util;

import com.fasterxml.jackson.databind.JsonNode;

public final class CricketBallLabelUtils {

  private CricketBallLabelUtils() {}

  public static String formatLabel(
      int runsOffBat, String extraType, int extraRuns, JsonNode wicketNode) {
    if (wicketNode != null && !wicketNode.isNull()) {
      String type = wicketNode.path("type").asText("W");
      if ("RETIRED_HURT".equals(type)) {
        return "RH";
      }
      if ("RETIRED_OUT".equals(type)) {
        return "RO";
      }
      return "W";
    }
    if ("WIDE".equals(extraType)) {
      return "Wd+" + Math.max(extraRuns, 1);
    }
    if ("NO_BALL".equals(extraType)) {
      return "Nb+" + (runsOffBat + extraRuns);
    }
    if ("BYE".equals(extraType)) {
      return "By" + extraRuns;
    }
    if ("LEG_BYE".equals(extraType)) {
      return "LB" + extraRuns;
    }
    if ("PENALTY".equals(extraType)) {
      return "Pen+" + Math.max(extraRuns, 1);
    }
    return String.valueOf(runsOffBat);
  }

  /** CSS chip variant for ball feed UI. */
  public static String chipVariant(
      int runsOffBat, String extraType, int extraRuns, JsonNode wicketNode) {
    if (wicketNode != null && !wicketNode.isNull()) {
      return celebrationVariant(wicketNode.path("type").asText("W"));
    }
    if ("WIDE".equals(extraType)) {
      return "wide";
    }
    if ("NO_BALL".equals(extraType)) {
      return "noball";
    }
    if ("BYE".equals(extraType) || "LEG_BYE".equals(extraType)) {
      return "bye";
    }
    if ("PENALTY".equals(extraType)) {
      return "penalty";
    }
    if (runsOffBat == 4) {
      return "four";
    }
    if (runsOffBat == 6) {
      return "six";
    }
    if (runsOffBat == 0 && extraRuns == 0) {
      return "dot";
    }
    return "runs";
  }

  /** Full-screen celebration variant (wicket sub-types, boundaries, retirements). */
  public static String celebrationVariant(String wicketType) {
    if (wicketType == null || wicketType.isBlank()) {
      return "wicket";
    }
    return switch (wicketType) {
      case "RETIRED_HURT" -> "retired_hurt";
      case "RETIRED_OUT" -> "retired_out";
      case "BOWLED" -> "wicket_bowled";
      case "CAUGHT", "CAUGHT_BOWLED" -> "wicket_caught";
      case "RUN_OUT" -> "wicket_runout";
      case "STUMPED" -> "wicket_stumped";
      case "LBW" -> "wicket_lbw";
      case "HIT_WICKET" -> "wicket_hit";
      default -> "wicket";
    };
  }

  public static int totalRuns(int runsOffBat, int extraRuns) {
    return runsOffBat + extraRuns;
  }
}
