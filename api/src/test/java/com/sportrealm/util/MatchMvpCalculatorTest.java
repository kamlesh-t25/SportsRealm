package com.sportrealm.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sportrealm.sport.cricket.CricketMatchState;
import org.junit.jupiter.api.Test;

class MatchMvpCalculatorTest {

  @Test
  void fromInningsStats_weightsRunsAndWickets() {
    CricketMatchState.PlayerInningsStats batter = new CricketMatchState.PlayerInningsStats();
    batter.setRuns(50);
    batter.setBalls(30);
    assertTrue(MatchMvpCalculator.fromInningsStats(batter) >= 50);

    CricketMatchState.PlayerInningsStats bowler = new CricketMatchState.PlayerInningsStats();
    bowler.setWickets(3);
    bowler.setBallsBowled(24);
    bowler.setRunsConceded(18);
    assertEquals(75 + 30, MatchMvpCalculator.fromInningsStats(bowler));
  }
}
