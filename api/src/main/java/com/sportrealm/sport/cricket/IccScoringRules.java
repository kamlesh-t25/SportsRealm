package com.sportrealm.sport.cricket;

/**
 * ICC-aligned helpers for strike rotation, dismissals, free hit, and extras.
 *
 * @see <a href="https://www.icc-cricket.com/about/cricket/rules-and-regulations">ICC Laws</a>
 */
final class IccScoringRules {

  private IccScoringRules() {}

  static boolean shouldRotateForCrossingRuns(int runsOffBat, String extraType, int extraRuns) {
    if ("WIDE".equals(extraType)) {
      return false;
    }
    int crossingRuns = runsOffBat;
    if ("BYE".equals(extraType) || "LEG_BYE".equals(extraType)) {
      crossingRuns += extraRuns;
    }
    return crossingRuns % 2 == 1;
  }

  static boolean countsAsTeamWicket(String wicketType) {
    return !"RETIRED_HURT".equals(wicketType);
  }

  /** Retirements happen between deliveries — not on a legal ball. */
  static boolean isOffBallRetirement(String wicketType) {
    return "RETIRED_HURT".equals(wicketType) || "RETIRED_OUT".equals(wicketType);
  }

  /** Bowler credited only for dismissals they cause directly (ICC Law 30). */
  static boolean creditsBowler(String wicketType) {
    return switch (wicketType) {
      case "CAUGHT", "CAUGHT_BOWLED", "BOWLED", "LBW", "STUMPED", "HIT_WICKET" -> true;
      default -> false;
    };
  }

  static Long defaultOutPlayerId(String wicketType, Long strikerId, Long nonStrikerId) {
    return switch (wicketType) {
      case "RUN_OUT" -> null;
      case "STUMPED", "BOWLED", "CAUGHT", "CAUGHT_BOWLED", "LBW", "HIT_WICKET" -> strikerId;
      default -> strikerId;
    };
  }

  /** On a free hit, only these modes of dismissal are valid (ICC Law 21.18). */
  static boolean isValidFreeHitDismissal(String wicketType) {
    return switch (wicketType) {
      case "RUN_OUT", "OBSTRUCTING_THE_FIELD", "HIT_WICKET", "HANDLED_BALL", "TIMED_OUT" -> true;
      default -> false;
    };
  }

  static boolean isPenaltyExtra(String extraType) {
    return "PENALTY".equals(extraType);
  }

  /** Free hit carries over if the free-hit delivery is a wide or no-ball. */
  static boolean freeHitCarriesOver(String extraType, boolean isLegal) {
    return !isLegal || "WIDE".equals(extraType) || "NO_BALL".equals(extraType);
  }

  static boolean triggersFreeHit(String extraType, boolean isLegal) {
    return !isLegal && "NO_BALL".equals(extraType);
  }
}
