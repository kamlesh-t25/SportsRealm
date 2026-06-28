package com.sportrealm.util;

import com.sportrealm.sport.cricket.CricketMatchState;

/** Match-level MVP index using the same weighting as {@link MvpPointsCalculator} (minus fielding). */
public final class MatchMvpCalculator {

  private MatchMvpCalculator() {}

  public static int fromInningsStats(CricketMatchState.PlayerInningsStats stats) {
    if (stats == null) {
      return 0;
    }
    int runs = stats.getRuns();
    int balls = stats.getBalls();
    int wickets = stats.getWickets();
    int ballsBowled = stats.getBallsBowled();
    int conceded = stats.getRunsConceded();

    int points = runs;
    points += wickets * 25;

    if (balls >= 10 && runs > 0) {
      double strikeRate = (double) runs / balls * 100;
      if (strikeRate >= 150) {
        points += (int) Math.floor(runs * 0.15);
      } else if (strikeRate >= 130) {
        points += (int) Math.floor(runs * 0.05);
      }
    }

    if (ballsBowled >= 12 && wickets > 0) {
      double economy = (double) conceded / ballsBowled * 6;
      if (economy <= 7) {
        points += wickets * 10;
      } else if (economy <= 8) {
        points += wickets * 5;
      }
    }

    return points;
  }

  public static boolean participated(CricketMatchState.PlayerInningsStats stats) {
    if (stats == null) {
      return false;
    }
    return stats.getBalls() > 0
        || stats.getBallsBowled() > 0
        || stats.getWickets() > 0
        || stats.isOut();
  }
}
