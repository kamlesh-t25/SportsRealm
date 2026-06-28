package com.sportrealm.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.dto.BallFeedEntry;
import com.sportrealm.sport.cricket.CricketMatchState;

/** Builds ball-feed entries and live over metadata from scoring events. */
public final class BallFeedEntryBuilder {

  private BallFeedEntryBuilder() {}

  public static BallFeedEntry fromEvent(JsonNode payload, long sequenceNum, String eventType) {
    if ("batsman.retire".equals(eventType)) {
      return fromRetirement(payload, sequenceNum);
    }
    return fromBall(payload, sequenceNum);
  }

  public static BallFeedEntry fromBall(JsonNode payload, long sequenceNum) {
    int runsOffBat = payload.path("runsOffBat").asInt(0);
    String extraType = normalizeExtraType(payload.path("extras").path("type").asText("NONE"));
    int extraRuns = payload.path("extras").path("runs").asInt(0);
    boolean isLegal = payload.path("isLegalDelivery").asBoolean(true);
    JsonNode wicketNode = payload.get("wicket");
    int totalRuns = CricketBallLabelUtils.totalRuns(runsOffBat, extraRuns);
    return new BallFeedEntry(
        CricketBallLabelUtils.formatLabel(runsOffBat, extraType, extraRuns, wicketNode),
        CricketBallLabelUtils.chipVariant(runsOffBat, extraType, extraRuns, wicketNode),
        runsOffBat,
        extraRuns,
        totalRuns,
        extraType,
        wicketNode != null && !wicketNode.isNull(),
        isLegal,
        sequenceNum);
  }

  public static BallFeedEntry fromRetirement(JsonNode payload, long sequenceNum) {
    String type = payload.path("type").asText("RETIRED_HURT");
    ObjectMapper mapper = new ObjectMapper();
    ObjectNode wicketNode = mapper.createObjectNode();
    wicketNode.put("type", type);
    return new BallFeedEntry(
        CricketBallLabelUtils.formatLabel(0, "NONE", 0, wicketNode),
        CricketBallLabelUtils.celebrationVariant(type),
        0,
        0,
        0,
        "NONE",
        true,
        false,
        sequenceNum);
  }

  /** 1-based over number for the delivery that was just recorded. */
  public static int overNumberAfterEvent(CricketMatchState state) {
    if (state.getBalls() == 0 && state.getOvers() > 0) {
      return state.getOvers();
    }
    return state.getOvers() + 1;
  }

  private static String normalizeExtraType(String extraType) {
    if (extraType == null || extraType.isBlank() || "null".equals(extraType)) {
      return "NONE";
    }
    return extraType;
  }
}
