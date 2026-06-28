package com.sportrealm.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sportrealm.sport.cricket.CricketMatchState.PlayerInningsStats;
import org.junit.jupiter.api.Test;

class CricketDismissalUtilsTest {

  @Test
  void formatsCaughtWithFielderAndBowler() {
    PlayerInningsStats stats = out("CAUGHT");
    stats.setDismissalFielderName("Virat Kohli");
    stats.setDismissalBowlerName("Mohammad Siraj");
    assertEquals("c V. Kohli b M. Siraj", CricketDismissalUtils.formatDismissal(stats));
  }

  @Test
  void formatsCaughtAndBowled() {
    PlayerInningsStats stats = out("CAUGHT_BOWLED");
    stats.setDismissalBowlerName("Jasprit Bumrah");
    assertEquals("c & b J. Bumrah", CricketDismissalUtils.formatDismissal(stats));
  }

  @Test
  void formatsBowled() {
    PlayerInningsStats stats = out("BOWLED");
    stats.setDismissalBowlerName("Ravindra Jadeja");
    assertEquals("b R. Jadeja", CricketDismissalUtils.formatDismissal(stats));
  }

  @Test
  void formatsRunOut() {
    PlayerInningsStats stats = out("RUN_OUT");
    stats.setDismissalFielderName("MS Dhoni");
    assertEquals("run out (M. Dhoni)", CricketDismissalUtils.formatDismissal(stats));
  }

  @Test
  void formatsStumped() {
    PlayerInningsStats stats = out("STUMPED");
    stats.setDismissalFielderName("MS Dhoni");
    stats.setDismissalBowlerName("Yuzvendra Chahal");
    assertEquals("st M. Dhoni b Y. Chahal", CricketDismissalUtils.formatDismissal(stats));
  }

  @Test
  void formatsNotOut() {
    PlayerInningsStats stats = new PlayerInningsStats();
    stats.setBalls(12);
    assertEquals("not out", CricketDismissalUtils.formatDismissal(stats));
  }

  private static PlayerInningsStats out(String wicketType) {
    PlayerInningsStats stats = new PlayerInningsStats();
    stats.setOut(true);
    stats.setWicketType(wicketType);
    return stats;
  }
}
