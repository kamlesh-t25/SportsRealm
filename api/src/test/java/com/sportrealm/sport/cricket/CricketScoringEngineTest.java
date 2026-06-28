package com.sportrealm.sport.cricket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sportrealm.sport.cricket.CricketScoringEngine.ScoringException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CricketScoringEngineTest {

  private static final Long HOME = 1L;
  private static final Long AWAY = 2L;
  private static final Long S = 10L;
  private static final Long NS = 11L;
  private static final Long B = 20L;
  private static final Long B2 = 21L;
  private static final Long NEW = 12L;

  private CricketScoringEngine engine;
  private ObjectMapper mapper;

  @BeforeEach
  void setUp() {
    mapper = new ObjectMapper();
    engine = new CricketScoringEngine(mapper);
  }

  @Test
  void oddRunRotatesStrike() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = bowl(state, 1, none(), true, null);
    assertEquals(NS, state.getStrikerId());
    assertEquals(S, state.getNonStrikerId());
  }

  @Test
  void wideDoesNotRotateStrike() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = bowl(state, 0, extra("WIDE", 1), false, null);
    assertEquals(S, state.getStrikerId());
  }

  @Test
  void byeOddRunRotatesStrike() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = bowl(state, 0, extra("BYE", 1), true, null);
    assertEquals(NS, state.getStrikerId());
  }

  @Test
  void endOfOverRotatesStrike() throws ScoringException {
    CricketMatchState state = liveInnings();
    for (int i = 0; i < 6; i++) {
      state = bowl(state, 0, none(), true, null);
    }
    assertEquals(1, state.getOvers());
    assertEquals(0, state.getBalls());
    assertEquals(NS, state.getStrikerId());
    assertEquals(B, state.getLastCompletedOverBowlerId());
  }

  @Test
  void cannotBowlConsecutiveOvers() throws ScoringException {
    CricketMatchState state = liveInnings();
    for (int i = 0; i < 6; i++) {
      state = bowl(state, 0, none(), true, null);
    }
    assertEquals(B, state.getLastCompletedOverBowlerId());

    CricketMatchState sameBowler = state;
    ScoringException ex =
        assertThrows(ScoringException.class, () -> bowl(sameBowler, 0, none(), true, null));
    assertTrue(ex.getMessage().contains("consecutive overs"));

    state = bowlWithBowler(state, B2, 0, none(), true, null);
    assertEquals(B2, state.getBowlerId());
    assertEquals(1, state.getBalls());
  }

  @Test
  void midOverBowlerChangeAllowed() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = bowl(state, 0, none(), true, null);
    state = bowl(state, 0, none(), true, null);
    state = bowlWithBowler(state, B2, 0, none(), true, null);
    assertEquals(B2, state.getBowlerId());
    assertEquals(3, state.getBalls());
  }

  @Test
  void bowlerSelectPersistsBeforeNextOver() throws ScoringException {
    CricketMatchState state = liveInnings();
    for (int i = 0; i < 6; i++) {
      state = bowl(state, 0, none(), true, null);
    }
    assertEquals(B, state.getLastCompletedOverBowlerId());

    ObjectNode select = mapper.createObjectNode();
    select.put("bowlerId", B2);
    select.put("bowlerName", "Bowler2");
    state = engine.applyEvent(state, "bowler.select", select);
    assertEquals(B2, state.getBowlerId());
    assertEquals(0, state.getBalls());

    state = bowl(state, 0, none(), true, null);
    assertEquals(B2, state.getBowlerId());
    assertEquals(1, state.getBalls());
  }

  @Test
  void bowlerSelectRejectsConsecutiveOver() throws ScoringException {
    CricketMatchState state = liveInnings();
    for (int i = 0; i < 6; i++) {
      state = bowl(state, 0, none(), true, null);
    }
    ObjectNode select = mapper.createObjectNode();
    select.put("bowlerId", B);
    CricketMatchState finalState = state;
    ScoringException ex =
        assertThrows(ScoringException.class, () -> engine.applyEvent(finalState, "bowler.select", select));
    assertTrue(ex.getMessage().contains("consecutive overs"));
  }

  @Test
  void runOutNonStrikerStrikerRemainsOnStrike() throws ScoringException {
    CricketMatchState state = liveInnings();
    ObjectNode w = mapper.createObjectNode();
    w.putObject("wicket").put("type", "RUN_OUT");
    w.put("wicketPlayerOutId", NS);
    w.put("newBatsmanId", NEW);
    w.put("newBatsmanName", "New");
    state = bowl(state, 0, none(), true, w);
    assertEquals(S, state.getStrikerId());
    assertEquals(NEW, state.getNonStrikerId());
    assertEquals(1, state.getWickets());
  }

  @Test
  void runOutStrikerNewBatterAtStrikerEnd() throws ScoringException {
    CricketMatchState state = liveInnings();
    ObjectNode w = mapper.createObjectNode();
    w.putObject("wicket").put("type", "RUN_OUT");
    w.put("wicketPlayerOutId", S);
    w.put("newBatsmanId", NEW);
    state = bowl(state, 0, none(), true, w);
    assertEquals(NEW, state.getStrikerId());
  }

  @Test
  void runOutWithSingleRotatesBeforeDismissal() throws ScoringException {
    CricketMatchState state = liveInnings();
    ObjectNode w = mapper.createObjectNode();
    w.putObject("wicket").put("type", "RUN_OUT");
    w.put("wicketPlayerOutId", S);
    w.put("newBatsmanId", NEW);
    state = bowl(state, 1, none(), true, w);
    assertEquals(NEW, state.getNonStrikerId());
    assertEquals(NS, state.getStrikerId());
  }

  @Test
  void bowledCreditsBowlerRunOutDoesNot() throws ScoringException {
    CricketMatchState state = liveInnings();
    ObjectNode bowled = mapper.createObjectNode();
    bowled.putObject("wicket").put("type", "BOWLED");
    bowled.put("wicketPlayerOutId", S);
    bowled.put("newBatsmanId", NEW);
    state = bowl(state, 0, none(), true, bowled);
    assertEquals(1, state.getBowlerWickets());
    var outStats = state.getPlayerStats().get(S);
    assertEquals("BOWLED", outStats.getWicketType());
    assertEquals(B, outStats.getDismissalBowlerId());
    assertEquals("Bowler", outStats.getDismissalBowlerName());

    ObjectNode runOut = mapper.createObjectNode();
    runOut.putObject("wicket").put("type", "RUN_OUT");
    runOut.put("wicketPlayerOutId", NS);
    runOut.put("newBatsmanId", NEW);
    state = bowl(state, 0, none(), true, runOut);
    assertEquals(1, state.getBowlerWickets());
  }

  @Test
  void midOverBowlerChangeTracksSeparateFigures() throws ScoringException {
    CricketMatchState state = liveInnings();
    for (int i = 0; i < 3; i++) {
      state = bowl(state, 0, none(), true, null);
    }
    ObjectNode swap = mapper.createObjectNode();
    swap.put("runsOffBat", 0);
    swap.put("isLegalDelivery", true);
    swap.putObject("extras").put("type", "NONE").put("runs", 0);
    swap.put("bowlerId", B2);
    swap.put("bowlerName", "Bowler Two");
    state = engine.applyEvent(state, "ball.bowled", swap);
    assertEquals(B2, state.getBowlerId());
    assertEquals(1, state.getBowlerBalls());
    assertEquals(3, state.getPlayerStats().get(B).getBallsBowled());
    assertEquals(1, state.getPlayerStats().get(B2).getBallsBowled());
  }

  @Test
  void noBallSetsFreeHitCaughtIsRejected() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = bowl(state, 0, extra("NO_BALL", 1), false, null);
    assertTrue(state.isFreeHitActive());

    ObjectNode caught = mapper.createObjectNode();
    caught.put("runsOffBat", 0);
    caught.put("isLegalDelivery", true);
    caught.putObject("extras").put("type", "NONE").put("runs", 0);
    caught.putObject("wicket").put("type", "CAUGHT");
    caught.put("wicketPlayerOutId", S);
    CricketMatchState finalState = state;
    assertThrows(ScoringException.class, () -> engine.applyEvent(finalState, "ball.bowled", caught));
  }

  @Test
  void freeHitRunOutIsAllowed() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = bowl(state, 0, extra("NO_BALL", 1), false, null);

    ObjectNode runOut = mapper.createObjectNode();
    runOut.put("runsOffBat", 0);
    runOut.put("isLegalDelivery", true);
    runOut.putObject("extras").put("type", "NONE").put("runs", 0);
    runOut.putObject("wicket").put("type", "RUN_OUT");
    runOut.put("wicketPlayerOutId", S);
    runOut.put("newBatsmanId", NEW);
    state = engine.applyEvent(state, "ball.bowled", runOut);
    assertEquals(1, state.getWickets());
    assertFalse(state.isFreeHitActive());
  }

  @Test
  void freeHitWideCarriesOver() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = bowl(state, 0, extra("NO_BALL", 1), false, null);
    state = bowl(state, 0, extra("WIDE", 1), false, null);
    assertTrue(state.isFreeHitActive());
  }

  @Test
  void penaltyRunsAddedToTotal() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = bowl(state, 0, extra("PENALTY", 5), false, null);
    assertEquals(5, state.getRuns());
    assertEquals(0, state.getPlayerStats().get(S).getRuns());
  }

  @Test
  void chaseTargetEndsInnings() throws ScoringException {
    CricketMatchState state = liveInnings();
    state.setInnings(2);
    state.setInnings1Runs(50);
    state.setTarget(51);
    state.setRuns(50);
    state = bowl(state, 1, none(), true, null);
    assertEquals("RESULT_PENDING", state.getStatus());
    assertEquals("WIN_WICKETS", state.getResultType());
  }

  @Test
  void tiedMatchSharedPointsWithoutSuperOver() throws ScoringException {
    CricketMatchState state = liveInnings();
    state.setSuperOverOnTie(false);
    state.setInnings(2);
    state.setInnings1Runs(100);
    state.setTarget(101);
    state.setRuns(100);
    state.setOvers(19);
    state.setBalls(5);
    state.setMaxOvers(20);
    state = bowl(state, 0, none(), true, null);
    assertEquals("RESULT_PENDING", state.getStatus());
    assertEquals("TIE", state.getResultType());
    assertFalse(state.isSuperOverRequired());
  }

  @Test
  void tiedMatchTriggersSuperOver() throws ScoringException {
    CricketMatchState state = liveInnings();
    state.setInnings(2);
    state.setInnings1Runs(100);
    state.setTarget(101);
    state.setRuns(100);
    state.setOvers(19);
    state.setBalls(5);
    state.setMaxOvers(20);
    state = bowl(state, 0, none(), true, null);
    assertEquals("SUPER_OVER_BREAK", state.getStatus());
    assertEquals("TIE", state.getResultType());
    assertTrue(state.isSuperOverRequired());
    assertEquals(1, state.getSuperOverNumber());
    assertEquals(100, state.getMainInnings2Runs());
  }

  @Test
  void superOverDecidedByHigherScore() throws ScoringException {
    CricketMatchState state = tiedAfterMainMatch();
    state = startSuperOver(state, AWAY, HOME, S, NS, B, List.of(S, NS, NEW));
    for (int i = 0; i < 6; i++) {
      state = bowl(state, 1, none(), true, null);
    }
    assertEquals("SUPER_OVER_BREAK", state.getStatus());
    assertEquals(6, state.getSuperOverFirstRuns());

    state = startSuperOver(state, HOME, AWAY, S, NS, B2, List.of(S, NS, NEW));
    state = bowl(state, 4, none(), true, null);
    state = bowl(state, 3, none(), true, null);
    assertEquals("RESULT_PENDING", state.getStatus());
    assertEquals("WIN_SUPER_OVER", state.getResultType());
    assertEquals(HOME, state.getWinnerTeamId());
    assertEquals(1, state.getMargin());
  }

  @Test
  void tiedSuperOverRepeats() throws ScoringException {
    CricketMatchState state = tiedAfterMainMatch();
    state = startSuperOver(state, AWAY, HOME, S, NS, B, List.of(S, NS, NEW));
    for (int i = 0; i < 6; i++) {
      state = bowl(state, 1, none(), true, null);
    }
    state = startSuperOver(state, HOME, AWAY, S, NS, B2, List.of(S, NS, NEW));
    for (int i = 0; i < 6; i++) {
      state = bowl(state, 1, none(), true, null);
    }
    assertEquals("SUPER_OVER_BREAK", state.getStatus());
    assertEquals(2, state.getSuperOverNumber());
    assertTrue(state.isSuperOverRequired());
  }

  private CricketMatchState tiedAfterMainMatch() throws ScoringException {
    CricketMatchState state = liveInnings();
    state.setInnings1Runs(100);
    state.setInnings1Wickets(0);
    state.setInnings1Overs(20);
    state.setInnings1Balls(0);
    state.setInnings1BattingTeamId(HOME);
    ObjectNode inn2 = mapper.createObjectNode();
    inn2.put("inningsNumber", 2);
    inn2.put("battingTeamId", AWAY);
    inn2.put("bowlingTeamId", HOME);
    inn2.put("strikerId", S);
    inn2.put("nonStrikerId", NS);
    inn2.put("bowlerId", B);
    state = engine.applyEvent(state, "innings.start", inn2);
    state.setRuns(100);
    state.setOvers(19);
    state.setBalls(5);
    state.setMaxOvers(20);
    state = bowl(state, 0, none(), true, null);
    assertEquals("SUPER_OVER_BREAK", state.getStatus());
    return state;
  }

  private CricketMatchState startSuperOver(
      CricketMatchState state,
      Long batting,
      Long bowling,
      Long striker,
      Long nonStriker,
      Long bowler,
      java.util.List<Long> nominated)
      throws ScoringException {
    ObjectNode so = mapper.createObjectNode();
    so.put("battingTeamId", batting);
    so.put("bowlingTeamId", bowling);
    so.put("strikerId", striker);
    so.put("nonStrikerId", nonStriker);
    so.put("bowlerId", bowler);
    so.put("superOverNumber", state.getSuperOverNumber());
    so.put("superOverHalf", state.getSuperOverHalf() == 0 ? 1 : 2);
    var arr = so.putArray("nominatedBatsmanIds");
    for (Long id : nominated) {
      arr.add(id);
    }
    return engine.applyEvent(state, "superover.start", so);
  }

  @Test
  void abandonMatchSharedPoints() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = bowl(state, 4, none(), true, null);
    state = bowl(state, 1, none(), true, null);
    ObjectNode abandon = mapper.createObjectNode();
    abandon.put("reason", "Rain — no result");
    state = engine.applyEvent(state, "match.abandon", abandon);
    assertEquals("RESULT_PENDING", state.getStatus());
    assertEquals("TIE", state.getResultType());
    assertTrue(state.isAbandonedMatch());
    assertNull(state.getWinnerTeamId());
    assertEquals(5, state.getInnings1Runs());
  }

  @Test
  void tiedMatchResult() throws ScoringException {
    CricketMatchState state = liveInnings();
    state.setInnings(2);
    state.setInnings1Runs(100);
    state.setTarget(101);
    state.setRuns(100);
    state.setOvers(19);
    state.setBalls(5);
    state.setMaxOvers(20);
    state = bowl(state, 0, none(), true, null);
    assertEquals("SUPER_OVER_BREAK", state.getStatus());
    assertEquals("TIE", state.getResultType());
  }

  @Test
  void retiredHurtRequiresReplacement() throws ScoringException {
    CricketMatchState state = liveInnings();
    ObjectNode retire = mapper.createObjectNode();
    retire.put("type", "RETIRED_HURT");
    retire.put("wicketPlayerOutId", S);
    assertThrows(ScoringException.class, () -> engine.applyEvent(state, "batsman.retire", retire));
  }

  @Test
  void retiredHurtViaBallRejected() throws ScoringException {
    CricketMatchState state = liveInnings();
    ObjectNode ball = mapper.createObjectNode();
    ball.put("runsOffBat", 0);
    ball.put("isLegalDelivery", true);
    ball.set("extras", none());
    ObjectNode wicket = ball.putObject("wicket");
    wicket.put("type", "RETIRED_HURT");
    ball.put("wicketPlayerOutId", S);
    assertThrows(ScoringException.class, () -> engine.applyEvent(state, "ball.bowled", ball));
  }

  @Test
  void retiredHurtDoesNotConsumeBall() throws ScoringException {
    CricketMatchState state = liveInnings();
    state.setBalls(3);
    state = retireHurt(state, S, NEW);
    assertEquals(3, state.getBalls());
    assertEquals(0, state.getWickets());
  }

  @Test
  void retiredHurtCanReturnLater() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = retireHurt(state, S, NEW);
    assertTrue(state.getPlayerStats().get(S).isRetiredHurt());
    assertTrue(state.getPlayerStats().get(S).isOut());
    assertEquals(0, state.getWickets());

    ObjectNode ball = mapper.createObjectNode();
    ball.put("runsOffBat", 0);
    ball.put("isLegalDelivery", true);
    ball.set("extras", none());
    ObjectNode wicket = ball.putObject("wicket");
    wicket.put("type", "BOWLED");
    ball.put("wicketPlayerOutId", NS);
    ball.put("newBatsmanId", S);
    ball.put("newBatsmanName", "Striker");
    state = engine.applyEvent(state, "ball.bowled", ball);

    assertFalse(state.getPlayerStats().get(S).isOut());
    assertFalse(state.getPlayerStats().get(S).isRetiredHurt());
    assertEquals(S, state.getNonStrikerId());
  }

  @Test
  void retiredOutCountsAsWicket() throws ScoringException {
    CricketMatchState state = liveInnings();
    state = retireOut(state, S, NEW);
    assertEquals(1, state.getWickets());
    assertTrue(state.getPlayerStats().get(S).isOut());
    assertFalse(state.getPlayerStats().get(S).isRetiredHurt());
  }

  private CricketMatchState retireHurt(CricketMatchState state, Long outId, Long replacementId)
      throws ScoringException {
    ObjectNode retire = mapper.createObjectNode();
    retire.put("type", "RETIRED_HURT");
    retire.put("wicketPlayerOutId", outId);
    retire.put("newBatsmanId", replacementId);
    retire.put("newBatsmanName", outId.equals(S) ? "Striker" : "NonStriker");
    return engine.applyEvent(state, "batsman.retire", retire);
  }

  private CricketMatchState retireOut(CricketMatchState state, Long outId, Long replacementId)
      throws ScoringException {
    ObjectNode retire = mapper.createObjectNode();
    retire.put("type", "RETIRED_OUT");
    retire.put("wicketPlayerOutId", outId);
    retire.put("newBatsmanId", replacementId);
    retire.put("newBatsmanName", outId.equals(S) ? "Striker" : "NonStriker");
    return engine.applyEvent(state, "batsman.retire", retire);
  }

  @Test
  void innings2StartAutoCorrectsBattingTeam() throws ScoringException {
    CricketMatchState state = liveInnings();
    state.setInnings1Runs(state.getRuns());
    state.setInnings1Wickets(state.getWickets());
    state.setInnings1Overs(state.getOvers());
    state.setInnings1Balls(state.getBalls());
    state.setInnings1BattingTeamId(state.getBattingTeamId());
    state.setStatus("INNINGS_BREAK");
    state.setInningsStarted(false);

    ObjectNode inn2 = mapper.createObjectNode();
    inn2.put("inningsNumber", 2);
    inn2.put("battingTeamId", HOME);
    inn2.put("bowlingTeamId", AWAY);
    inn2.put("strikerId", NEW);
    inn2.put("nonStrikerId", NS);
    inn2.put("bowlerId", B);
    state = engine.applyEvent(state, "innings.start", inn2);

    assertEquals(AWAY, state.getBattingTeamId());
    assertEquals(HOME, state.getBowlingTeamId());
  }

  @Test
  void inningsStartRejectsSameStrikerAndNonStriker() throws ScoringException {
    CricketMatchState state = liveInnings();
    state.setInnings1Runs(state.getRuns());
    state.setInnings1Wickets(state.getWickets());
    state.setInnings1Overs(state.getOvers());
    state.setInnings1Balls(state.getBalls());
    state.setInnings1BattingTeamId(state.getBattingTeamId());
    state.setStatus("INNINGS_BREAK");
    state.setInningsStarted(false);

    ObjectNode inn2 = mapper.createObjectNode();
    inn2.put("inningsNumber", 2);
    inn2.put("battingTeamId", AWAY);
    inn2.put("bowlingTeamId", HOME);
    inn2.put("strikerId", S);
    inn2.put("nonStrikerId", S);
    inn2.put("bowlerId", B);

    ScoringException ex =
        org.junit.jupiter.api.Assertions.assertThrows(
            ScoringException.class, () -> engine.applyEvent(state, "innings.start", inn2));
    org.junit.jupiter.api.Assertions.assertTrue(
        ex.getMessage().contains("Striker and non-striker must be different"));
  }

  private CricketMatchState liveInnings() throws ScoringException {
    CricketMatchState state = engine.initialState(99L, HOME, AWAY, 20);
    ObjectNode toss = mapper.createObjectNode();
    toss.put("winnerTeamId", HOME);
    toss.put("elected", "BAT");
    state = engine.applyEvent(state, "match.toss", toss);

    ObjectNode inn = mapper.createObjectNode();
    inn.put("inningsNumber", 1);
    inn.put("battingTeamId", HOME);
    inn.put("bowlingTeamId", AWAY);
    inn.put("strikerId", S);
    inn.put("nonStrikerId", NS);
    inn.put("bowlerId", B);
    inn.put("strikerName", "Striker");
    inn.put("nonStrikerName", "NonStriker");
    inn.put("bowlerName", "Bowler");
    return engine.applyEvent(state, "innings.start", inn);
  }

  private CricketMatchState bowl(
      CricketMatchState state, int runs, ObjectNode extras, boolean legal, ObjectNode wicketPayload)
      throws ScoringException {
    return bowlWithBowler(state, state.getBowlerId(), runs, extras, legal, wicketPayload);
  }

  private CricketMatchState bowlWithBowler(
      CricketMatchState state,
      Long bowlerId,
      int runs,
      ObjectNode extras,
      boolean legal,
      ObjectNode wicketPayload)
      throws ScoringException {
    ObjectNode ball = wicketPayload != null ? wicketPayload : mapper.createObjectNode();
    ball.put("runsOffBat", runs);
    ball.put("isLegalDelivery", legal);
    ball.set("extras", extras);
    if (bowlerId != null) {
      ball.put("bowlerId", bowlerId);
    }
    if (wicketPayload == null) {
      ball.put("runsOffBat", runs);
      ball.put("isLegalDelivery", legal);
      ball.set("extras", extras);
    }
    return engine.applyEvent(state, "ball.bowled", ball);
  }

  private ObjectNode none() {
    return extra("NONE", 0);
  }

  private ObjectNode extra(String type, int runs) {
    ObjectNode e = mapper.createObjectNode();
    e.put("type", type);
    e.put("runs", runs);
    return e;
  }
}
