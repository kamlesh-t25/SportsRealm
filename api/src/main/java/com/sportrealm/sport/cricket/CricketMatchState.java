package com.sportrealm.sport.cricket;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CricketMatchState {
  private Long matchId;
  private String status = "SCHEDULED";
  private int maxOvers = 20;
  private Long homeTeamId;
  private Long awayTeamId;
  private Long tossWinnerTeamId;
  private String tossChoice;
  private int innings;
  private Long battingTeamId;
  private Long bowlingTeamId;
  private int runs;
  private int wickets;
  private int overs;
  private int balls;
  private Integer target;
  private Long strikerId;
  private String strikerName;
  private int strikerRuns;
  private int strikerBalls;
  private Long nonStrikerId;
  private String nonStrikerName;
  private int nonStrikerRuns;
  private int nonStrikerBalls;
  private Long bowlerId;
  private String bowlerName;
  private int bowlerOvers;
  private int bowlerBalls;
  private int bowlerRuns;
  private int bowlerWickets;
  private List<String> recentBalls = new ArrayList<>();
  private Map<Long, PlayerInningsStats> playerStats = new HashMap<>();
  private int innings1Runs;
  private int innings1Wickets;
  private int innings1Overs;
  private int innings1Balls;
  private Long innings1BattingTeamId;
  private String resultType;
  private Long winnerTeamId;
  private Integer margin;
  private String marginUnit;
  private boolean inningsStarted;
  private boolean matchStarted;

  private int partnershipRuns;
  private int partnershipBalls;
  private int originalMaxOvers;
  private String rainNotes;

  /** Play halted mid-match; status is STOPPED until resumed. */
  private boolean paused;
  private String pauseReason;
  /** Engine status to restore on match.resume (e.g. LIVE, INNINGS_BREAK). */
  private String statusBeforePause;
  /** Match ended early (weather etc.) — shared points, scorecard editable before confirm. */
  private boolean abandonedMatch;
  /** Next fair delivery is a free hit after a no-ball (ICC Law 21.18). */
  private boolean freeHitActive;

  /** Bowler who finished the previous completed over; cannot bowl the next over. */
  private Long lastCompletedOverBowlerId;

  /** ICC super over on tie when true; when false, league/group matches can end shared. */
  private boolean superOverOnTie = true;

  /** Main match ended level; ICC super over required before final result. */
  private boolean superOverRequired;
  /** 1-based super over attempt (repeated until a winner). */
  private int superOverNumber;
  /** 0 = break before SO innings 1; 1 = SO innings 1 done; 2 = SO innings 2 in progress or done. */
  private int superOverHalf;
  /** Currently batting in a super over innings. */
  private boolean superOverActive;
  /** ICC: max two dismissals per super over innings. */
  private int superOverMaxWickets = 2;

  private int mainInnings2Runs;
  private int mainInnings2Wickets;
  private int mainInnings2Overs;
  private int mainInnings2Balls;
  private Long mainInnings2BattingTeamId;

  private int superOverFirstRuns;
  private int superOverFirstWickets;
  private Long superOverFirstBattingTeamId;

  private List<Long> superOverNominatedBatsmanIds = new ArrayList<>();

  /** Current run rate (runs per over) for batting innings. */
  public Double currentRunRate() {
    int totalBalls = overs * 6 + balls;
    if (totalBalls == 0) {
      return null;
    }
    return runs * 6.0 / totalBalls;
  }

  /** Required run rate in chase innings. */
  public Double requiredRunRate() {
    if (target == null || innings != 2) {
      return null;
    }
    int ballsRemaining = maxOvers * 6 - (overs * 6 + balls);
    if (ballsRemaining <= 0) {
      return null;
    }
    int runsNeeded = target - runs;
    if (runsNeeded <= 0) {
      return 0.0;
    }
    return runsNeeded * 6.0 / ballsRemaining;
  }

  @Data
  public static class PlayerInningsStats {
    private Long playerId;
    private String name;
    private int runs;
    private int balls;
    private int fours;
    private int sixes;
    private int wickets;
    private int ballsBowled;
    private int runsConceded;
    private boolean out;
    private boolean retiredHurt;
    private String wicketType;
    private Long dismissalBowlerId;
    private String dismissalBowlerName;
    private Long dismissalFielderId;
    private String dismissalFielderName;
  }

  public String scoreDisplay() {
    return runs + "/" + wickets + " (" + overs + "." + balls + ")";
  }
}
