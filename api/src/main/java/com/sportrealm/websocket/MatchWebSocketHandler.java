package com.sportrealm.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.dto.BallFeedEntry;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.service.LiveScoreService;
import com.sportrealm.service.ScoringService;
import com.sportrealm.service.TournamentService;
import com.sportrealm.sport.cricket.CricketMatchState;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class MatchWebSocketHandler extends TextWebSocketHandler {

  private final ObjectMapper objectMapper;
  private final LiveScoreService liveScoreService;
  private final MatchRepository matchRepository;
  private final TournamentService tournamentService;
  private final ScoringService scoringService;
  private final Map<Long, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();

  public MatchWebSocketHandler(
      ObjectMapper objectMapper,
      LiveScoreService liveScoreService,
      MatchRepository matchRepository,
      TournamentService tournamentService,
      @Lazy ScoringService scoringService) {
    this.objectMapper = objectMapper;
    this.liveScoreService = liveScoreService;
    this.matchRepository = matchRepository;
    this.tournamentService = tournamentService;
    this.scoringService = scoringService;
  }

  @Override
  public void afterConnectionEstablished(WebSocketSession session) throws Exception {
    Long matchId = matchId(session);
    if (matchId != null) {
      rooms.computeIfAbsent(matchId, k -> ConcurrentHashMap.newKeySet()).add(session);
      sendInitialState(session, matchId);
    }
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    Long matchId = matchId(session);
    if (matchId != null) {
      Set<WebSocketSession> set = rooms.get(matchId);
      if (set != null) {
        set.remove(session);
      }
    }
  }

  public void broadcast(Long matchId, CricketMatchState state) {
    broadcastJson(matchId, Map.of("type", "state.full", "payload", state));
  }

  public void broadcastBallFeedUpdate(
      Long matchId,
      long sequenceNum,
      BallFeedEntry ball,
      int innings,
      int overNumber,
      int runsInOver,
      String wicketType) {
    java.util.Map<String, Object> ballMap = new java.util.HashMap<>();
    ballMap.put("label", ball.label());
    ballMap.put("variant", ball.variant());
    ballMap.put("runsOffBat", ball.runsOffBat());
    ballMap.put("extraRuns", ball.extraRuns());
    ballMap.put("totalRuns", ball.totalRuns());
    ballMap.put("extraType", ball.extraType());
    ballMap.put("wicket", ball.wicket());
    ballMap.put("legalDelivery", ball.legalDelivery());
    ballMap.put("sequenceNum", ball.sequenceNum());

    java.util.Map<String, Object> payload = new java.util.HashMap<>();
    payload.put("sequenceNum", sequenceNum);
    payload.put("variant", ball.variant());
    payload.put("label", ball.label());
    payload.put("totalRuns", ball.totalRuns());
    payload.put("innings", innings);
    payload.put("overNumber", overNumber);
    payload.put("runsInOver", runsInOver);
    payload.put("ball", ballMap);
    if (wicketType != null && !wicketType.isBlank()) {
      payload.put("wicketType", wicketType);
    }
    broadcastJson(matchId, Map.of("type", "event.ball", "payload", payload));
  }

  public void broadcastFeedResync(Long matchId, long latestSequence, int innings) {
    broadcastJson(
        matchId,
        Map.of(
            "type",
            "event.feed.resync",
            "payload",
            Map.of("latestSequence", latestSequence, "innings", innings)));
  }

  public void broadcastBallEvent(
      Long matchId, long sequenceNum, String variant, String label, int totalRuns) {
    broadcastBallEvent(matchId, sequenceNum, variant, label, totalRuns, null, false);
  }

  public void broadcastBallEvent(
      Long matchId,
      long sequenceNum,
      String variant,
      String label,
      int totalRuns,
      String wicketType,
      boolean preview) {
    java.util.Map<String, Object> payload = new java.util.HashMap<>();
    payload.put("sequenceNum", sequenceNum);
    payload.put("variant", variant);
    payload.put("label", label);
    payload.put("totalRuns", totalRuns);
    if (wicketType != null && !wicketType.isBlank()) {
      payload.put("wicketType", wicketType);
    }
    payload.put("preview", preview);
    broadcastJson(matchId, Map.of("type", "event.ball", "payload", payload));
  }

  public void broadcastCelebration(
      Long matchId, String variant, String label, String wicketType, String previewId) {
    java.util.Map<String, Object> payload = new java.util.HashMap<>();
    payload.put("variant", variant);
    if (label != null) {
      payload.put("label", label);
    }
    if (wicketType != null && !wicketType.isBlank()) {
      payload.put("wicketType", wicketType);
    }
    if (previewId != null && !previewId.isBlank()) {
      payload.put("previewId", previewId);
    }
    payload.put("preview", true);
    broadcastJson(matchId, Map.of("type", "event.celebration", "payload", payload));
  }

  private void broadcastJson(Long matchId, Map<String, Object> body) {
    Set<WebSocketSession> sessions = rooms.get(matchId);
    if (sessions == null || sessions.isEmpty()) {
      return;
    }
    try {
      String payload = objectMapper.writeValueAsString(body);
      TextMessage message = new TextMessage(payload);
      for (WebSocketSession session : sessions) {
        if (session.isOpen()) {
          session.sendMessage(message);
        }
      }
    } catch (IOException ignored) {
      // Best effort broadcast
    }
  }

  private void sendInitialState(WebSocketSession session, Long matchId) {
    CricketMatchState state = resolveCurrentState(matchId);
    if (state == null || !session.isOpen()) {
      return;
    }
    try {
      String payload =
          objectMapper.writeValueAsString(Map.of("type", "state.full", "payload", state));
      session.sendMessage(new TextMessage(payload));
    } catch (IOException ignored) {
      // Best effort — client will refresh via REST
    }
  }

  private CricketMatchState resolveCurrentState(Long matchId) {
    CricketMatchState state = liveScoreService.getState(matchId);
    if (state != null) {
      return state;
    }
    Optional<MatchEntity> match = matchRepository.findById(matchId);
    if (match.isEmpty()) {
      return null;
    }
    try {
      return scoringService.loadOrInitState(
          match.get(), tournamentService.get(match.get().getTournamentId()));
    } catch (Exception ignored) {
      return null;
    }
  }

  private Long matchId(WebSocketSession session) {
    String path = session.getUri() != null ? session.getUri().getPath() : "";
    // /ws/matches/{id}
    String[] parts = path.split("/");
    if (parts.length >= 4) {
      try {
        return Long.parseLong(parts[3]);
      } catch (NumberFormatException e) {
        return null;
      }
    }
    return null;
  }
}
