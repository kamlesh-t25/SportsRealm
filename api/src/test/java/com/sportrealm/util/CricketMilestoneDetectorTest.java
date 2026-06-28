package com.sportrealm.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sportrealm.domain.MatchEventEntity;
import com.sportrealm.sport.cricket.CricketScoringEngine;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CricketMilestoneDetectorTest {

  private final ObjectMapper mapper = new ObjectMapper();
  private final CricketScoringEngine engine = new CricketScoringEngine(mapper);

  @Test
  void detect_bowlerHatTrick() throws Exception {
    List<MatchEventEntity> events = new ArrayList<>();
    events.add(ball(1, 10, true, 10));
    events.add(ball(2, 10, true, 10));
    events.add(ball(3, 10, true, 10));

    var milestone = CricketMilestoneDetector.detect(events, engine);
    assertTrue(milestone.isPresent());
    assertEquals("hat_trick_bowler", milestone.get().variant());
  }

  @Test
  void detect_threeSixes() throws Exception {
    List<MatchEventEntity> events = new ArrayList<>();
    events.add(six(1, 5));
    events.add(six(2, 5));
    events.add(six(3, 5));

    var milestone = CricketMilestoneDetector.detect(events, engine);
    assertTrue(milestone.isPresent());
    assertEquals("hat_trick_sixes", milestone.get().variant());
  }

  private MatchEventEntity ball(long seq, long bowlerId, boolean wicket, long strikerId) throws Exception {
    ObjectNode payload = mapper.createObjectNode();
    payload.put("bowlerId", bowlerId);
    payload.put("strikerId", strikerId);
    payload.put("runsOffBat", 0);
    payload.put("isLegalDelivery", true);
    payload.putObject("extras").put("type", "NONE").put("runs", 0);
    if (wicket) {
      payload.putObject("wicket").put("type", "BOWLED");
    }
    return event(seq, payload);
  }

  private MatchEventEntity six(long seq, long strikerId) throws Exception {
    ObjectNode payload = mapper.createObjectNode();
    payload.put("bowlerId", 10);
    payload.put("strikerId", strikerId);
    payload.put("runsOffBat", 6);
    payload.put("isLegalDelivery", true);
    payload.putObject("extras").put("type", "NONE").put("runs", 0);
    return event(seq, payload);
  }

  private MatchEventEntity event(long seq, ObjectNode payload) throws Exception {
    MatchEventEntity e = new MatchEventEntity();
    e.setSequenceNum(seq);
    e.setEventType("ball.bowled");
    e.setPayloadJson(mapper.writeValueAsString(payload));
    return e;
  }
}
