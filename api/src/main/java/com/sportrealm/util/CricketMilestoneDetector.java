package com.sportrealm.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.sportrealm.domain.MatchEventEntity;
import com.sportrealm.sport.cricket.CricketScoringEngine;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Detects ICC-style scoring milestones for live celebrations. */
public final class CricketMilestoneDetector {

  private CricketMilestoneDetector() {}

  public record Milestone(String variant, String title, String subtitle) {}

  public static Optional<Milestone> detect(
      List<MatchEventEntity> allEvents, CricketScoringEngine engine) {
    List<MatchEventEntity> recentBalls = recentBallEvents(allEvents, 3);
    if (recentBalls.size() < 3) {
      return Optional.empty();
    }
    Optional<Milestone> hatTrick = detectBowlerHatTrick(recentBalls, engine);
    if (hatTrick.isPresent()) {
      return hatTrick;
    }
    Optional<Milestone> sixHatTrick = detectBatsmanSixHatTrick(recentBalls, engine);
    if (sixHatTrick.isPresent()) {
      return sixHatTrick;
    }
    return detectThreeConsecutiveFours(recentBalls, engine);
  }

  private static List<MatchEventEntity> recentBallEvents(
      List<MatchEventEntity> allEvents, int count) {
    List<MatchEventEntity> balls = new ArrayList<>();
    for (int i = allEvents.size() - 1; i >= 0 && balls.size() < count; i--) {
      MatchEventEntity event = allEvents.get(i);
      if ("ball.bowled".equals(event.getEventType())) {
        balls.add(event);
      }
    }
    balls.sort(Comparator.comparingLong(MatchEventEntity::getSequenceNum));
    return balls;
  }

  private static Optional<Milestone> detectBowlerHatTrick(
      List<MatchEventEntity> lastThree, CricketScoringEngine engine) {
    Long bowlerId = null;
    for (MatchEventEntity event : lastThree) {
      JsonNode payload;
      try {
        payload = engine.parsePayload(event.getPayloadJson());
      } catch (CricketScoringEngine.ScoringException e) {
        return Optional.empty();
      }
      JsonNode wicket = payload.get("wicket");
      if (wicket == null || wicket.isNull()) {
        return Optional.empty();
      }
      if (!payload.path("isLegalDelivery").asBoolean(true)) {
        return Optional.empty();
      }
      long eventBowlerId = payload.path("bowlerId").asLong(0);
      if (eventBowlerId == 0) {
        return Optional.empty();
      }
      if (bowlerId == null) {
        bowlerId = eventBowlerId;
      } else if (bowlerId != eventBowlerId) {
        return Optional.empty();
      }
    }
    return Optional.of(new Milestone("hat_trick_bowler", "HAT-TRICK!", "Three wickets in three balls"));
  }

  private static Optional<Milestone> detectBatsmanSixHatTrick(
      List<MatchEventEntity> lastThree, CricketScoringEngine engine) {
    Long strikerId = null;
    for (MatchEventEntity event : lastThree) {
      JsonNode payload;
      try {
        payload = engine.parsePayload(event.getPayloadJson());
      } catch (CricketScoringEngine.ScoringException e) {
        return Optional.empty();
      }
      if (payload.has("wicket") && !payload.get("wicket").isNull()) {
        return Optional.empty();
      }
      if (!payload.path("isLegalDelivery").asBoolean(true)) {
        return Optional.empty();
      }
      if (payload.path("runsOffBat").asInt(0) != 6) {
        return Optional.empty();
      }
      long eventStriker = payload.path("strikerId").asLong(0);
      if (eventStriker == 0) {
        return Optional.empty();
      }
      if (strikerId == null) {
        strikerId = eventStriker;
      } else if (strikerId != eventStriker) {
        return Optional.empty();
      }
    }
    return Optional.of(new Milestone("hat_trick_sixes", "THREE SIXES!", "Maximum ×3 in a row"));
  }

  private static Optional<Milestone> detectThreeConsecutiveFours(
      List<MatchEventEntity> lastThree, CricketScoringEngine engine) {
    for (MatchEventEntity event : lastThree) {
      JsonNode payload;
      try {
        payload = engine.parsePayload(event.getPayloadJson());
      } catch (CricketScoringEngine.ScoringException e) {
        return Optional.empty();
      }
      if (payload.has("wicket") && !payload.get("wicket").isNull()) {
        return Optional.empty();
      }
      if (!payload.path("isLegalDelivery").asBoolean(true)) {
        return Optional.empty();
      }
      if (payload.path("runsOffBat").asInt(0) != 4) {
        return Optional.empty();
      }
    }
    return Optional.of(new Milestone("three_fours", "THREE FOURS!", "Boundary burst"));
  }
}
