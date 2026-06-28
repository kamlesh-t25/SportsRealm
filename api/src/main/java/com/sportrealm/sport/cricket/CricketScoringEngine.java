package com.sportrealm.sport.cricket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class CricketScoringEngine {

  private final ObjectMapper objectMapper;

  public CricketScoringEngine(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public CricketMatchState initialState(
      Long matchId, Long homeTeamId, Long awayTeamId, int maxOvers) {
    CricketMatchState state = new CricketMatchState();
    state.setMatchId(matchId);
    state.setHomeTeamId(homeTeamId);
    state.setAwayTeamId(awayTeamId);
    state.setMaxOvers(maxOvers);
    state.setOriginalMaxOvers(maxOvers);
    state.setStatus("SCHEDULED");
    return state;
  }

  public CricketMatchState applyEvent(CricketMatchState state, String eventType, JsonNode payload)
      throws ScoringException {
    return switch (eventType) {
      case "match.toss" -> applyToss(state, payload);
      case "innings.start" -> applyInningsStart(state, payload);
      case "superover.start" -> applySuperOverStart(state, payload);
      case "ball.bowled" -> applyBall(state, payload);
      case "batsman.retire" -> applyRetirement(state, payload);
      case "bowler.select" -> applyBowlerSelect(state, payload);
      case "match.rain" -> applyRain(state, payload);
      case "match.pause" -> applyPause(state, payload);
      case "match.resume" -> applyResume(state);
      case "match.abandon" -> applyAbandon(state, payload);
      case "match.score.edit" -> applyScoreEdit(state, payload);
      case "innings.end" -> applyInningsEnd(state);
      case "match.end" -> applyMatchEnd(state, payload);
      default -> throw new ScoringException("Unknown event type: " + eventType);
    };
  }

  private CricketMatchState applyToss(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (state.isMatchStarted()) {
      throw new ScoringException("Toss already recorded");
    }
    Long winnerId = payload.get("winnerTeamId").asLong();
    String elected = payload.get("elected").asText();
    if (!winnerId.equals(state.getHomeTeamId()) && !winnerId.equals(state.getAwayTeamId())) {
      throw new ScoringException("Invalid toss winner team");
    }
    if (!"BAT".equals(elected) && !"BOWL".equals(elected)) {
      throw new ScoringException("Elected must be BAT or BOWL");
    }
    state.setTossWinnerTeamId(winnerId);
    state.setTossChoice(elected);
    state.setStatus("SCHEDULED");
    return state;
  }

  private CricketMatchState applyInningsStart(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (state.isSuperOverRequired() || state.isSuperOverActive()) {
      throw new ScoringException("Use super over start during super over");
    }
    int inningsNum = payload.get("inningsNumber").asInt();
    if (inningsNum != 1 && inningsNum != 2) {
      throw new ScoringException("Invalid innings number");
    }
    if (inningsNum == 1 && state.getTossWinnerTeamId() == null) {
      throw new ScoringException("Record toss before starting innings");
    }
    Long battingTeamId = payload.get("battingTeamId").asLong();
    Long bowlingTeamId = payload.get("bowlingTeamId").asLong();
    if (battingTeamId.equals(bowlingTeamId)) {
      throw new ScoringException("Batting and bowling teams must differ");
    }
    Long strikerId = payload.get("strikerId").asLong();
    Long nonStrikerId = payload.get("nonStrikerId").asLong();
    Long bowlerId = payload.get("bowlerId").asLong();
    validateInningsOpeners(strikerId, nonStrikerId, bowlerId);
    state.setInnings(inningsNum);
    if (inningsNum == 2 && state.getInnings1BattingTeamId() != null) {
      Long expectedBatting = otherTeamId(state, state.getInnings1BattingTeamId());
      if (battingTeamId.equals(state.getInnings1BattingTeamId())) {
        battingTeamId = expectedBatting;
        bowlingTeamId = state.getInnings1BattingTeamId();
      }
    }
    state.setBattingTeamId(battingTeamId);
    state.setBowlingTeamId(bowlingTeamId);
    state.setStrikerId(strikerId);
    state.setNonStrikerId(nonStrikerId);
    state.setBowlerId(bowlerId);
    state.setStrikerName(textOrNull(payload, "strikerName"));
    state.setNonStrikerName(textOrNull(payload, "nonStrikerName"));
    state.setBowlerName(textOrNull(payload, "bowlerName"));
    state.setRuns(0);
    state.setWickets(0);
    state.setOvers(0);
    state.setBalls(0);
    state.setStrikerRuns(0);
    state.setStrikerBalls(0);
    state.setNonStrikerRuns(0);
    state.setNonStrikerBalls(0);
    state.setBowlerOvers(0);
    state.setBowlerBalls(0);
    state.setBowlerRuns(0);
    state.setBowlerWickets(0);
    state.setRecentBalls(new java.util.ArrayList<>());
    state.setPartnershipRuns(0);
    state.setPartnershipBalls(0);
    state.setInningsStarted(true);
    state.setMatchStarted(true);
    state.setStatus("LIVE");
    if (inningsNum == 2) {
      state.setTarget(state.getInnings1Runs() + 1);
    }
    initPlayerStats(state);
    return state;
  }

  private CricketMatchState applySuperOverStart(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (!state.isSuperOverRequired()) {
      throw new ScoringException("Super over not required for this match");
    }
    if (!"SUPER_OVER_BREAK".equals(state.getStatus())) {
      throw new ScoringException("Super over can only start during a super over break");
    }

    Long battingTeamId = payload.get("battingTeamId").asLong();
    Long bowlingTeamId = payload.get("bowlingTeamId").asLong();
    Long expectedBatting = expectedSuperOverBattingTeamId(state);
    if (!battingTeamId.equals(expectedBatting)) {
      throw new ScoringException(
          "ICC rule: "
              + (state.getSuperOverHalf() == 0
                  ? "team that batted second in the main match"
                  : "the other team")
              + " must bat in this super over innings");
    }
    if (!isValidTeamId(state, battingTeamId) || !isValidTeamId(state, bowlingTeamId)) {
      throw new ScoringException("Invalid team for super over");
    }
    if (battingTeamId.equals(bowlingTeamId)) {
      throw new ScoringException("Batting and bowling teams must differ");
    }

    java.util.List<Long> nominated = new java.util.ArrayList<>();
    if (payload.has("nominatedBatsmanIds") && payload.get("nominatedBatsmanIds").isArray()) {
      for (JsonNode idNode : payload.get("nominatedBatsmanIds")) {
        nominated.add(idNode.asLong());
      }
    }
    if (nominated.size() != 3) {
      throw new ScoringException("Nominate exactly three batters for the super over");
    }
    Long strikerId = payload.get("strikerId").asLong();
    Long nonStrikerId = payload.get("nonStrikerId").asLong();
    if (!nominated.contains(strikerId) || !nominated.contains(nonStrikerId)) {
      throw new ScoringException("Striker and non-striker must be among nominated batters");
    }
    Long bowlerId = payload.get("bowlerId").asLong();
    validateInningsOpeners(strikerId, nonStrikerId, bowlerId);

    int half = state.getSuperOverHalf() == 0 ? 1 : 2;
    resetCurrentInningsCounters(state);
    state.setSuperOverHalf(half);
    state.setSuperOverActive(true);
    state.setMaxOvers(1);
    state.setInnings(2 + half);
    state.setBattingTeamId(battingTeamId);
    state.setBowlingTeamId(bowlingTeamId);
    state.setStrikerId(strikerId);
    state.setNonStrikerId(nonStrikerId);
    state.setBowlerId(bowlerId);
    state.setStrikerName(textOrNull(payload, "strikerName"));
    state.setNonStrikerName(textOrNull(payload, "nonStrikerName"));
    state.setBowlerName(textOrNull(payload, "bowlerName"));
    state.setSuperOverNominatedBatsmanIds(nominated);
    state.setInningsStarted(true);
    state.setStatus("LIVE");
    state.setFreeHitActive(false);
    if (half == 2) {
      state.setTarget(state.getSuperOverFirstRuns() + 1);
    } else {
      state.setTarget(null);
    }
    initPlayerStats(state);
    return state;
  }

  private static Long expectedSuperOverBattingTeamId(CricketMatchState state) {
    if (state.getSuperOverHalf() == 0) {
      return state.getMainInnings2BattingTeamId();
    }
    Long first = state.getSuperOverFirstBattingTeamId();
    if (first == null) {
      return null;
    }
    return first.equals(state.getHomeTeamId()) ? state.getAwayTeamId() : state.getHomeTeamId();
  }

  private static boolean isValidTeamId(CricketMatchState state, Long teamId) {
    return teamId.equals(state.getHomeTeamId()) || teamId.equals(state.getAwayTeamId());
  }

  private void resetCurrentInningsCounters(CricketMatchState state) {
    state.setRuns(0);
    state.setWickets(0);
    state.setOvers(0);
    state.setBalls(0);
    state.setStrikerRuns(0);
    state.setStrikerBalls(0);
    state.setNonStrikerRuns(0);
    state.setNonStrikerBalls(0);
    state.setBowlerOvers(0);
    state.setBowlerBalls(0);
    state.setBowlerRuns(0);
    state.setBowlerWickets(0);
    state.setRecentBalls(new java.util.ArrayList<>());
    state.setPartnershipRuns(0);
    state.setPartnershipBalls(0);
    state.setLastCompletedOverBowlerId(null);
  }

  private void validateInningsOpeners(Long strikerId, Long nonStrikerId, Long bowlerId)
      throws ScoringException {
    if (strikerId <= 0 || nonStrikerId <= 0 || bowlerId <= 0) {
      throw new ScoringException("Select striker, non-striker, and opening bowler before starting");
    }
    if (strikerId.equals(nonStrikerId)) {
      throw new ScoringException("Striker and non-striker must be different players");
    }
    if (strikerId.equals(bowlerId) || nonStrikerId.equals(bowlerId)) {
      throw new ScoringException("Opening bowler must not be a batter at the crease");
    }
  }

  private void initPlayerStats(CricketMatchState state) {
    ensurePlayer(state, state.getStrikerId(), state.getStrikerName());
    ensurePlayer(state, state.getNonStrikerId(), state.getNonStrikerName());
    ensurePlayer(state, state.getBowlerId(), state.getBowlerName());
  }

  private CricketMatchState applyBall(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (!state.isInningsStarted()) {
      throw new ScoringException("Innings not started");
    }
    if (isMatchLocked(state.getStatus())) {
      throw new ScoringException("Match already completed");
    }
    if (state.isPaused() || "STOPPED".equals(state.getStatus())) {
      throw new ScoringException("Match is stopped — resume play to continue scoring");
    }

    validateBowlerForNewOver(state, payload);

    boolean wasFreeHit = state.isFreeHitActive();

    int runsOffBat = payload.path("runsOffBat").asInt(0);
    String extraType = payload.path("extras").path("type").asText("NONE");
    int extraRuns = payload.path("extras").path("runs").asInt(0);
    boolean isLegal = payload.path("isLegalDelivery").asBoolean(true);
    JsonNode wicketNode = payload.get("wicket");
    if (wicketNode != null && !wicketNode.isNull()) {
      String retirementType = wicketNode.path("type").asText("");
      if (IccScoringRules.isOffBallRetirement(retirementType)) {
        throw new ScoringException(
            "Retired hurt/out is recorded between deliveries — use the Ret button, not a ball");
      }
    }

    int totalRuns = runsOffBat + extraRuns;
    state.setRuns(state.getRuns() + totalRuns);

    if (payload.has("bowlerId") && !payload.get("bowlerId").isNull()) {
      Long nextBowlerId = payload.get("bowlerId").asLong();
      if (!nextBowlerId.equals(state.getBowlerId())) {
        if (state.isSuperOverActive()) {
          throw new ScoringException("ICC super over: one bowler bowls the entire over");
        }
        rejectConsecutiveOverBowler(state, nextBowlerId);
        switchBowler(state, nextBowlerId, textOrNull(payload, "bowlerName"));
      }
    }

    state.setBowlerRuns(state.getBowlerRuns() + totalRuns);

    CricketMatchState.PlayerInningsStats strikerStats = getStats(state, state.getStrikerId());
    CricketMatchState.PlayerInningsStats bowlerStats = getStats(state, state.getBowlerId());

    if (isLegal) {
      strikerStats.setBalls(strikerStats.getBalls() + 1);
      state.setStrikerBalls(state.getStrikerBalls() + 1);
      bowlerStats.setBallsBowled(bowlerStats.getBallsBowled() + 1);
      state.setBowlerBalls(state.getBowlerBalls() + 1);
      if (state.getBowlerBalls() >= 6) {
        state.setBowlerBalls(0);
        state.setBowlerOvers(state.getBowlerOvers() + 1);
      }
    }

    if (runsOffBat > 0 && !IccScoringRules.isPenaltyExtra(extraType)) {
      strikerStats.setRuns(strikerStats.getRuns() + runsOffBat);
      state.setStrikerRuns(state.getStrikerRuns() + runsOffBat);
      if (runsOffBat == 4) {
        strikerStats.setFours(strikerStats.getFours() + 1);
      }
      if (runsOffBat == 6) {
        strikerStats.setSixes(strikerStats.getSixes() + 1);
      }
    }

    String ballLabel =
        com.sportrealm.util.CricketBallLabelUtils.formatLabel(
            runsOffBat, extraType, extraRuns, wicketNode);
    state.getRecentBalls().add(ballLabel);
    if (state.getRecentBalls().size() > 12) {
      state.getRecentBalls().remove(0);
    }

    if (IccScoringRules.shouldRotateForCrossingRuns(runsOffBat, extraType, extraRuns)) {
      rotateStrike(state);
      strikerStats = getStats(state, state.getStrikerId());
    }

    if (wicketNode != null && !wicketNode.isNull()) {
      String wicketType = wicketNode.path("type").asText("CAUGHT");
      if (state.isFreeHitActive() && !IccScoringRules.isValidFreeHitDismissal(wicketType)) {
        throw new ScoringException("Batter not out on free hit for " + wicketType);
      }
      applyWicket(state, payload, wicketNode, bowlerStats);
    }

    if (isLegal) {
      state.setBalls(state.getBalls() + 1);
      if (state.getBalls() >= 6) {
        state.setBalls(0);
        state.setOvers(state.getOvers() + 1);
        rotateStrike(state);
        if (!state.isSuperOverActive()) {
          state.setLastCompletedOverBowlerId(state.getBowlerId());
        }
      }
    }

    syncBatsmanFromStats(state);
    bowlerStats.setRunsConceded(bowlerStats.getRunsConceded() + totalRuns);

    if (isLegal) {
      state.setPartnershipRuns(state.getPartnershipRuns() + totalRuns);
      state.setPartnershipBalls(state.getPartnershipBalls() + 1);
      if (wicketNode != null
          && !wicketNode.isNull()
          && IccScoringRules.countsAsTeamWicket(wicketNode.path("type").asText("CAUGHT"))) {
        state.setPartnershipRuns(0);
        state.setPartnershipBalls(0);
      }
    }

    updateFreeHitState(state, wasFreeHit, extraType, isLegal);

    if (isInningsComplete(state)) {
      if (state.isSuperOverActive()) {
        completeSuperOverInnings(state);
      } else if (state.getInnings() == 1) {
        saveInnings1(state);
        state.setStatus("INNINGS_BREAK");
        state.setInningsStarted(false);
      } else {
        finalizeResult(state);
      }
    }
    return state;
  }

  private boolean isInningsComplete(CricketMatchState state) {
    if (state.isSuperOverActive()) {
      if (state.getWickets() >= state.getSuperOverMaxWickets()) {
        return true;
      }
      if (state.getOvers() >= 1 && state.getBalls() == 0) {
        return true;
      }
      if (state.getSuperOverHalf() == 2
          && state.getTarget() != null
          && state.getRuns() >= state.getTarget()) {
        return true;
      }
      return false;
    }
    if (state.getWickets() >= 10) {
      return true;
    }
    if (state.getOvers() >= state.getMaxOvers()
        && state.getBalls() >= 0
        && (state.getOvers() > state.getMaxOvers()
            || (state.getOvers() == state.getMaxOvers() && state.getBalls() == 0))) {
      return true;
    }
    if (state.getInnings() == 2
        && state.getTarget() != null
        && state.getRuns() >= state.getTarget()) {
      return true;
    }
    return false;
  }

  private void applyWicket(
      CricketMatchState state,
      JsonNode payload,
      JsonNode wicketNode,
      CricketMatchState.PlayerInningsStats bowlerStats)
      throws ScoringException {
    String wicketType = wicketNode.path("type").asText("CAUGHT");
    Long outId =
        payload.has("wicketPlayerOutId") && !payload.get("wicketPlayerOutId").isNull()
            ? payload.get("wicketPlayerOutId").asLong()
            : IccScoringRules.defaultOutPlayerId(
                wicketType, state.getStrikerId(), state.getNonStrikerId());
    if (outId == null) {
      outId = state.getStrikerId();
    }

    CricketMatchState.PlayerInningsStats outStats = getStats(state, outId);
    outStats.setOut(true);
    outStats.setWicketType(wicketType);
    if ("RETIRED_HURT".equals(wicketType)) {
      outStats.setRetiredHurt(true);
    }
    recordDismissalDetails(state, wicketNode, wicketType, outStats);
    if (IccScoringRules.countsAsTeamWicket(wicketType)) {
      state.setWickets(state.getWickets() + 1);
      if (IccScoringRules.creditsBowler(wicketType)) {
        bowlerStats.setWickets(bowlerStats.getWickets() + 1);
        state.setBowlerWickets(state.getBowlerWickets() + 1);
      }
    }
    if (payload.has("newBatsmanId") && !payload.get("newBatsmanId").isNull()) {
      Long newId = payload.get("newBatsmanId").asLong();
      String newName = textOrNull(payload, "newBatsmanName");
      if (state.isSuperOverActive()
          && !state.getSuperOverNominatedBatsmanIds().contains(newId)) {
        throw new ScoringException("Replacement batter must be among nominated super over batters");
      }
      prepareReturningBatsman(state, newId);
      if (outId.equals(state.getStrikerId())) {
        state.setStrikerId(newId);
        state.setStrikerName(newName);
        state.setStrikerRuns(0);
        state.setStrikerBalls(0);
      } else {
        state.setNonStrikerId(newId);
        state.setNonStrikerName(newName);
        state.setNonStrikerRuns(0);
        state.setNonStrikerBalls(0);
      }
      ensurePlayer(state, newId, newName);
      syncBatsmanFromStats(state);
    } else if (("RETIRED_HURT".equals(wicketType) || "RETIRED_OUT".equals(wicketType))
        && state.getWickets() < 10) {
      throw new ScoringException("Select a replacement batter");
    } else if (state.isSuperOverActive()
        && IccScoringRules.countsAsTeamWicket(wicketType)
        && state.getWickets() == 1) {
      throw new ScoringException("Select a nominated replacement batter for the super over");
    }
  }

  private void updateFreeHitState(
      CricketMatchState state, boolean wasFreeHit, String extraType, boolean isLegal) {
    if (IccScoringRules.triggersFreeHit(extraType, isLegal)) {
      state.setFreeHitActive(true);
    } else if (wasFreeHit && IccScoringRules.freeHitCarriesOver(extraType, isLegal)) {
      state.setFreeHitActive(true);
    } else if (wasFreeHit && isLegal) {
      state.setFreeHitActive(false);
    }
  }

  private CricketMatchState applyRetirement(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (!state.isInningsStarted()) {
      throw new ScoringException("Innings not started");
    }
    if (isMatchLocked(state.getStatus())) {
      throw new ScoringException("Match already completed");
    }
    if (state.isPaused() || "STOPPED".equals(state.getStatus())) {
      throw new ScoringException("Match is stopped — resume play to continue scoring");
    }

    String wicketType = payload.path("type").asText("");
    if (!IccScoringRules.isOffBallRetirement(wicketType)) {
      throw new ScoringException("Invalid retirement type");
    }

    ObjectNode wicketNode = objectMapper.createObjectNode();
    wicketNode.put("type", wicketType);

    CricketMatchState.PlayerInningsStats bowlerStats = getStats(state, state.getBowlerId());
    applyWicket(state, payload, wicketNode, bowlerStats);

    String ballLabel =
        com.sportrealm.util.CricketBallLabelUtils.formatLabel(0, "NONE", 0, wicketNode);
    state.getRecentBalls().add(ballLabel);
    if (state.getRecentBalls().size() > 12) {
      state.getRecentBalls().remove(0);
    }

    if (isInningsComplete(state)) {
      if (state.isSuperOverActive()) {
        completeSuperOverInnings(state);
      } else if (state.getInnings() == 1) {
        saveInnings1(state);
        state.setStatus("INNINGS_BREAK");
        state.setInningsStarted(false);
      } else {
        finalizeResult(state);
      }
    }
    return state;
  }

  private void recordDismissalDetails(
      CricketMatchState state,
      JsonNode wicketNode,
      String wicketType,
      CricketMatchState.PlayerInningsStats outStats) {
    if (IccScoringRules.isOffBallRetirement(wicketType)) {
      return;
    }
    Long bowlerId = state.getBowlerId();
    String bowlerName = resolvePlayerName(state, bowlerId, state.getBowlerName());

    if (IccScoringRules.creditsBowler(wicketType)) {
      outStats.setDismissalBowlerId(bowlerId);
      outStats.setDismissalBowlerName(bowlerName);
    }

    Long fielderId = null;
    String fielderName = null;
    if (wicketNode.has("fielderId") && !wicketNode.get("fielderId").isNull()) {
      fielderId = wicketNode.get("fielderId").asLong();
      fielderName = resolvePlayerName(state, fielderId, textOrNull(wicketNode, "fielderName"));
      ensurePlayer(state, fielderId, fielderName);
    } else if ("CAUGHT_BOWLED".equals(wicketType)) {
      fielderId = bowlerId;
      fielderName = bowlerName;
    }

    if (fielderId != null || fielderName != null) {
      outStats.setDismissalFielderId(fielderId);
      outStats.setDismissalFielderName(fielderName);
    }
  }

  private static String resolvePlayerName(CricketMatchState state, Long playerId, String preferred) {
    if (preferred != null && !preferred.isBlank()) {
      return preferred;
    }
    if (playerId == null) {
      return null;
    }
    CricketMatchState.PlayerInningsStats stats = state.getPlayerStats().get(playerId);
    if (stats != null && stats.getName() != null && !stats.getName().isBlank()) {
      return stats.getName();
    }
    return null;
  }

  private void switchBowler(CricketMatchState state, Long newBowlerId, String newBowlerName) {
    state.setBowlerId(newBowlerId);
    state.setBowlerName(newBowlerName);
    ensurePlayer(state, newBowlerId, newBowlerName);
    CricketMatchState.PlayerInningsStats bs = getStats(state, newBowlerId);
    int balls = bs.getBallsBowled();
    state.setBowlerOvers(balls / 6);
    state.setBowlerBalls(balls % 6);
    state.setBowlerRuns(bs.getRunsConceded());
    state.setBowlerWickets(bs.getWickets());
  }

  private CricketMatchState applyBowlerSelect(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (!state.isInningsStarted()) {
      throw new ScoringException("Innings not started");
    }
    if (isMatchLocked(state.getStatus())) {
      throw new ScoringException("Match already completed");
    }
    if (state.isPaused() || "STOPPED".equals(state.getStatus())) {
      throw new ScoringException("Match is stopped — resume play to continue scoring");
    }
    if (state.isSuperOverActive()) {
      throw new ScoringException("ICC super over: one bowler bowls the entire over");
    }
    Long newBowlerId = payload.get("bowlerId").asLong();
    String newBowlerName = textOrNull(payload, "bowlerName");
    if (state.getBalls() == 0 && state.getLastCompletedOverBowlerId() != null) {
      rejectConsecutiveOverBowler(state, newBowlerId);
    }
    if (newBowlerId.equals(state.getBowlerId())) {
      return state;
    }
    switchBowler(state, newBowlerId, newBowlerName);
    return state;
  }

  /** At the start of a new over, the previous over's bowler cannot bowl again. */
  private void validateBowlerForNewOver(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (state.isSuperOverActive()) {
      return;
    }
    if (state.getLastCompletedOverBowlerId() == null || state.getBalls() != 0) {
      return;
    }
    Long bowlerForBall = resolveBowlerForDelivery(state, payload);
    rejectConsecutiveOverBowler(state, bowlerForBall);
  }

  private static Long resolveBowlerForDelivery(CricketMatchState state, JsonNode payload) {
    if (payload.has("bowlerId") && !payload.get("bowlerId").isNull()) {
      return payload.get("bowlerId").asLong();
    }
    return state.getBowlerId();
  }

  private static void rejectConsecutiveOverBowler(CricketMatchState state, Long bowlerId)
      throws ScoringException {
    if (bowlerId == null || state.getLastCompletedOverBowlerId() == null) {
      return;
    }
    if (state.getBalls() != 0) {
      return;
    }
    if (bowlerId.equals(state.getLastCompletedOverBowlerId())) {
      throw new ScoringException(
          "A bowler cannot bowl consecutive overs — select a different bowler for this over");
    }
  }

  private static boolean countsAsWicket(String wicketType) {
    return IccScoringRules.countsAsTeamWicket(wicketType);
  }

  private CricketMatchState applyPause(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (!state.isMatchStarted()) {
      throw new ScoringException("Match has not started");
    }
    if (isMatchLocked(state.getStatus())) {
      throw new ScoringException("Match already completed");
    }
    if (state.isPaused() || "STOPPED".equals(state.getStatus())) {
      return state;
    }
    state.setStatusBeforePause(state.getStatus());
    state.setPauseReason(payload.path("reason").asText("Play stopped"));
    state.setPaused(true);
    state.setStatus("STOPPED");
    return state;
  }

  private CricketMatchState applyResume(CricketMatchState state) throws ScoringException {
    if (!state.isPaused() && !"STOPPED".equals(state.getStatus())) {
      throw new ScoringException("Match is not stopped");
    }
    String restore = state.getStatusBeforePause();
    if (restore == null || restore.isBlank()) {
      restore = "LIVE";
    }
    state.setStatus(restore);
    state.setPaused(false);
    state.setPauseReason(null);
    state.setStatusBeforePause(null);
    return state;
  }

  private CricketMatchState applyAbandon(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (!state.isMatchStarted()) {
      throw new ScoringException("Match has not started");
    }
    if (isMatchLocked(state.getStatus())) {
      throw new ScoringException("Match already completed");
    }
    if (state.getInnings() >= 1 && state.isInningsStarted()) {
      saveInnings1IfNeeded(state);
    }
    if (state.getInnings() >= 2 && state.isInningsStarted()) {
      Long inn2Bat = state.getBattingTeamId();
      if (state.getInnings1BattingTeamId() != null
          && inn2Bat != null
          && inn2Bat.equals(state.getInnings1BattingTeamId())) {
        inn2Bat = otherTeamId(state, state.getInnings1BattingTeamId());
      }
      state.setMainInnings2Runs(state.getRuns());
      state.setMainInnings2Wickets(state.getWickets());
      state.setMainInnings2Overs(state.getOvers());
      state.setMainInnings2Balls(state.getBalls());
      state.setMainInnings2BattingTeamId(inn2Bat);
    }
    String reason = payload.path("reason").asText("Match abandoned — no result");
    state.setPaused(false);
    state.setPauseReason(null);
    state.setStatusBeforePause(null);
    state.setAbandonedMatch(true);
    state.setStatus("RESULT_PENDING");
    state.setResultType("TIE");
    state.setWinnerTeamId(null);
    state.setMargin(null);
    state.setMarginUnit(null);
    state.setInningsStarted(false);
    state.setRainNotes(
        state.getRainNotes() == null || state.getRainNotes().isBlank()
            ? reason
            : state.getRainNotes() + " · " + reason);
    return state;
  }

  private void saveInnings1IfNeeded(CricketMatchState state) {
    if (state.getInnings() == 1 && state.isInningsStarted()) {
      saveInnings1(state);
    }
  }

  private CricketMatchState applyScoreEdit(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (!"RESULT_PENDING".equals(state.getStatus())) {
      throw new ScoringException("Can only edit scorecard before confirming result");
    }
    if (!state.isAbandonedMatch()) {
      throw new ScoringException("Scorecard edit is only available for abandoned matches");
    }
    if (payload.has("innings1Runs")) {
      state.setInnings1Runs(payload.get("innings1Runs").asInt());
    }
    if (payload.has("innings1Wickets")) {
      state.setInnings1Wickets(payload.get("innings1Wickets").asInt());
    }
    if (payload.has("innings1Overs")) {
      state.setInnings1Overs(payload.get("innings1Overs").asInt());
    }
    if (payload.has("innings1Balls")) {
      state.setInnings1Balls(payload.get("innings1Balls").asInt());
    }
    if (payload.has("innings2Runs")) {
      int runs = payload.get("innings2Runs").asInt();
      state.setMainInnings2Runs(runs);
      if (state.getInnings() >= 2) {
        state.setRuns(runs);
      }
    }
    if (payload.has("innings2Wickets")) {
      int wkts = payload.get("innings2Wickets").asInt();
      state.setMainInnings2Wickets(wkts);
      if (state.getInnings() >= 2) {
        state.setWickets(wkts);
      }
    }
    if (payload.has("innings2Overs")) {
      int overs = payload.get("innings2Overs").asInt();
      state.setMainInnings2Overs(overs);
      if (state.getInnings() >= 2) {
        state.setOvers(overs);
      }
    }
    if (payload.has("innings2Balls")) {
      int balls = payload.get("innings2Balls").asInt();
      state.setMainInnings2Balls(balls);
      if (state.getInnings() >= 2) {
        state.setBalls(balls);
      }
    }
    return state;
  }

  private CricketMatchState applyRain(CricketMatchState state, JsonNode payload)
      throws ScoringException {
    if (state.isSuperOverRequired() || state.isSuperOverActive()) {
      throw new ScoringException("Rain adjustment does not apply during super over");
    }
    if (!state.isMatchStarted() || isMatchLocked(state.getStatus())) {
      throw new ScoringException("Cannot apply rain rule in current state");
    }
    int reducedOvers = payload.get("reducedOvers").asInt();
    if (reducedOvers < 1 || reducedOvers > state.getOriginalMaxOvers()) {
      throw new ScoringException("Invalid reduced overs");
    }
    state.setMaxOvers(reducedOvers);
    state.setRainNotes(payload.path("note").asText("Rain interruption — overs reduced"));
    if (state.getInnings() == 2 && state.getInnings1Runs() > 0) {
      double factor = (double) reducedOvers / state.getOriginalMaxOvers();
      int revisedTarget = (int) Math.ceil(state.getInnings1Runs() * factor) + 1;
      state.setTarget(revisedTarget);
    }
    return state;
  }

  private void saveInnings1(CricketMatchState state) {
    state.setInnings1Runs(state.getRuns());
    state.setInnings1Wickets(state.getWickets());
    state.setInnings1Overs(state.getOvers());
    state.setInnings1Balls(state.getBalls());
    state.setInnings1BattingTeamId(state.getBattingTeamId());
  }

  private CricketMatchState applyInningsEnd(CricketMatchState state) {
    if (state.getInnings() == 1) {
      saveInnings1(state);
      state.setStatus("INNINGS_BREAK");
      state.setInningsStarted(false);
    }
    return state;
  }

  private CricketMatchState applyMatchEnd(CricketMatchState state, JsonNode payload) {
    state.setStatus("RESULT_PENDING");
    state.setResultType(payload.path("resultType").asText());
    if (payload.has("winnerTeamId") && !payload.get("winnerTeamId").isNull()) {
      state.setWinnerTeamId(payload.get("winnerTeamId").asLong());
    }
    if (payload.has("margin")) {
      state.setMargin(payload.get("margin").asInt());
    }
    state.setMarginUnit(payload.path("marginUnit").asText(null));
    if (state.getResultType() == null || state.getResultType().isBlank()) {
      finalizeResult(state);
    }
    return state;
  }

  private void finalizeResult(CricketMatchState state) {
    if (state.getInnings() < 2 || state.isSuperOverActive()) {
      return;
    }
    int target = state.getInnings1Runs() + 1;
    if (state.getRuns() >= target) {
      state.setStatus("RESULT_PENDING");
      state.setResultType("WIN_WICKETS");
      state.setWinnerTeamId(state.getBattingTeamId());
      state.setMargin(10 - state.getWickets());
      state.setMarginUnit("WICKETS");
    } else if (state.getRuns() == state.getInnings1Runs()) {
      saveMainInnings2AtTie(state);
      if (state.isSuperOverOnTie()) {
        state.setSuperOverRequired(true);
        state.setSuperOverNumber(1);
        state.setSuperOverHalf(0);
        state.setSuperOverActive(false);
        state.setInningsStarted(false);
        state.setStatus("SUPER_OVER_BREAK");
        state.setResultType("TIE");
        state.setWinnerTeamId(null);
        state.setMargin(null);
        state.setMarginUnit(null);
      } else {
        state.setStatus("RESULT_PENDING");
        state.setResultType("TIE");
        state.setWinnerTeamId(null);
        state.setMargin(null);
        state.setMarginUnit(null);
        state.setInningsStarted(false);
      }
    } else {
      state.setStatus("RESULT_PENDING");
      state.setResultType("WIN_RUNS");
      Long bowlingTeamId = state.getBowlingTeamId();
      state.setWinnerTeamId(bowlingTeamId);
      state.setMargin(state.getInnings1Runs() - state.getRuns());
      state.setMarginUnit("RUNS");
    }
  }

  private void saveMainInnings2AtTie(CricketMatchState state) {
    state.setMainInnings2Runs(state.getRuns());
    state.setMainInnings2Wickets(state.getWickets());
    state.setMainInnings2Overs(state.getOvers());
    state.setMainInnings2Balls(state.getBalls());
    state.setMainInnings2BattingTeamId(state.getBattingTeamId());
  }

  private void completeSuperOverInnings(CricketMatchState state) {
    if (state.getSuperOverHalf() == 1) {
      state.setSuperOverFirstRuns(state.getRuns());
      state.setSuperOverFirstWickets(state.getWickets());
      state.setSuperOverFirstBattingTeamId(state.getBattingTeamId());
      state.setSuperOverActive(false);
      state.setInningsStarted(false);
      state.setStatus("SUPER_OVER_BREAK");
      return;
    }
    finalizeSuperOverResult(state);
  }

  private void finalizeSuperOverResult(CricketMatchState state) {
    int first = state.getSuperOverFirstRuns();
    int second = state.getRuns();
    Long firstTeam = state.getSuperOverFirstBattingTeamId();
    Long secondTeam = state.getBattingTeamId();

    if (second > first) {
      state.setWinnerTeamId(secondTeam);
      state.setMargin(second - first);
    } else if (second < first) {
      state.setWinnerTeamId(firstTeam);
      state.setMargin(first - second);
    } else {
      state.setSuperOverNumber(state.getSuperOverNumber() + 1);
      state.setSuperOverHalf(0);
      state.setSuperOverFirstRuns(0);
      state.setSuperOverFirstWickets(0);
      state.setSuperOverFirstBattingTeamId(null);
      state.setSuperOverActive(false);
      state.setInningsStarted(false);
      state.setStatus("SUPER_OVER_BREAK");
      state.setResultType("TIE");
      state.setWinnerTeamId(null);
      state.setMargin(null);
      state.setMarginUnit(null);
      return;
    }

    state.setResultType("WIN_SUPER_OVER");
    state.setMarginUnit("SUPER_OVER_RUNS");
    state.setStatus("RESULT_PENDING");
    state.setSuperOverActive(false);
    state.setInningsStarted(false);
  }

  private static boolean isMatchLocked(String status) {
    return "COMPLETED".equals(status) || "RESULT_PENDING".equals(status);
  }

  private static Long otherTeamId(CricketMatchState state, Long teamId) {
    return teamId.equals(state.getHomeTeamId()) ? state.getAwayTeamId() : state.getHomeTeamId();
  }

  private void prepareReturningBatsman(CricketMatchState state, Long playerId) {
    CricketMatchState.PlayerInningsStats stats = getStats(state, playerId);
    if (stats.isRetiredHurt() && stats.isOut()) {
      stats.setOut(false);
      stats.setRetiredHurt(false);
      stats.setWicketType(null);
    }
  }

  private void rotateStrike(CricketMatchState state) {
    Long sId = state.getStrikerId();
    String sName = state.getStrikerName();
    int sRuns = state.getStrikerRuns();
    int sBalls = state.getStrikerBalls();
    state.setStrikerId(state.getNonStrikerId());
    state.setStrikerName(state.getNonStrikerName());
    state.setStrikerRuns(state.getNonStrikerRuns());
    state.setStrikerBalls(state.getNonStrikerBalls());
    state.setNonStrikerId(sId);
    state.setNonStrikerName(sName);
    state.setNonStrikerRuns(sRuns);
    state.setNonStrikerBalls(sBalls);
  }

  private void syncBatsmanFromStats(CricketMatchState state) {
    CricketMatchState.PlayerInningsStats s = getStats(state, state.getStrikerId());
    state.setStrikerRuns(s.getRuns());
    state.setStrikerBalls(s.getBalls());
    CricketMatchState.PlayerInningsStats ns = getStats(state, state.getNonStrikerId());
    state.setNonStrikerRuns(ns.getRuns());
    state.setNonStrikerBalls(ns.getBalls());
  }

  private CricketMatchState.PlayerInningsStats getStats(CricketMatchState state, Long playerId) {
    return state.getPlayerStats().computeIfAbsent(playerId, id -> {
      CricketMatchState.PlayerInningsStats stats = new CricketMatchState.PlayerInningsStats();
      stats.setPlayerId(id);
      return stats;
    });
  }

  private void ensurePlayer(CricketMatchState state, Long playerId, String name) {
    CricketMatchState.PlayerInningsStats stats = getStats(state, playerId);
    stats.setPlayerId(playerId);
    if (name != null) {
      stats.setName(name);
    }
  }

  private String textOrNull(JsonNode node, String field) {
    return node.has(field) && !node.get(field).isNull() ? node.get(field).asText() : null;
  }

  public JsonNode parsePayload(String json) throws ScoringException {
    try {
      return objectMapper.readTree(json);
    } catch (Exception e) {
      throw new ScoringException("Invalid JSON payload");
    }
  }

  public static class ScoringException extends Exception {
    public ScoringException(String message) {
      super(message);
    }
  }
}
