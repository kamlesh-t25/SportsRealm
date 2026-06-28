package com.sportrealm.util;

import com.sportrealm.domain.PlayerTournamentStatsEntity;

/**
 * Tournament MVP index inspired by ICC T20 league practice (e.g. IPL impact-style weighting):
 * batting runs, wicket value, fielding contributions, and efficiency bonuses for strike rate and
 * economy. ICC does not publish one fixed tournament-MVP formula; this mirrors common professional
 * T20 composite ratings.
 */
public final class MvpPointsCalculator {

  private static final int POINTS_PER_WICKET = 25;
  private static final int POINTS_PER_CATCH = 8;
  private static final int POINTS_PER_STUMPING = 12;
  private static final int POINTS_PER_RUN_OUT = 12;

  private MvpPointsCalculator() {}

  public static int calculate(PlayerTournamentStatsEntity s) {
    int runs = s.getRuns();
    int balls = s.getBallsFaced();
    int wickets = s.getWickets();
    int ballsBowled = s.getBallsBowled();
    int conceded = s.getRunsConceded();

    int points = runs;
    points += wickets * POINTS_PER_WICKET;
    points += s.getCatches() * POINTS_PER_CATCH;
    points += s.getStumpings() * POINTS_PER_STUMPING;
    points += s.getRunOuts() * POINTS_PER_RUN_OUT;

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
}
