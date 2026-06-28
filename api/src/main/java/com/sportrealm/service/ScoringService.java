package com.sportrealm.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.MatchEntity.TossChoice;
import com.sportrealm.domain.MatchEventEntity;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.dto.BallFeedEntry;
import com.sportrealm.dto.BallRequest;
import com.sportrealm.dto.BowlerSelectRequest;
import com.sportrealm.dto.CelebrationPreviewRequest;
import com.sportrealm.dto.InningsStartRequest;
import com.sportrealm.dto.MatchAbandonRequest;
import com.sportrealm.dto.MatchPauseRequest;
import com.sportrealm.dto.RetireBatsmanRequest;
import com.sportrealm.dto.ScoreEditRequest;
import com.sportrealm.dto.RainInterruptionRequest;
import com.sportrealm.dto.SuperOverStartRequest;
import com.sportrealm.dto.TossRequest;
import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.repository.MatchEventRepository;
import com.sportrealm.repository.MatchOfficialRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.sport.cricket.CricketMatchState;
import com.sportrealm.sport.cricket.CricketScoringEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.sportrealm.sport.cricket.CricketScoringEngine.ScoringException;
import com.sportrealm.util.BallFeedEntryBuilder;
import com.sportrealm.util.CricketBallLabelUtils;
import com.sportrealm.util.CricketMilestoneDetector;
import com.sportrealm.websocket.MatchWebSocketHandler;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ScoringService {

  private static final Logger log = LoggerFactory.getLogger(ScoringService.class);

  private static final Set<String> UNDOABLE_EVENT_TYPES =
      Set.of(
          "ball.bowled",
          "batsman.retire",
          "bowler.select",
          "match.rain",
          "match.pause",
          "match.resume",
          "match.abandon",
          "match.score.edit",
          "match.toss",
          "innings.start",
          "superover.start",
          "innings.end",
          "match.end");

  private final MatchRepository matchRepository;
  private final MatchEventRepository eventRepository;
  private final MatchOfficialRepository officialRepository;
  private final TournamentRepository tournamentRepository;
  private final TournamentService tournamentService;
  private final CricketScoringEngine engine;
  private final ObjectMapper objectMapper;
  private final LiveScoreService liveScoreService;
  private final StandingsService standingsService;
  private final MatchWebSocketHandler webSocketHandler;
  private final BracketService bracketService;
  private final PlayerService playerService;
  private final OrganizationService organizationService;
  private final MatchRulesService matchRulesService;
  private final PlayingXiService playingXiService;
  private final MatchService matchService;

  public ScoringService(
      MatchRepository matchRepository,
      MatchEventRepository eventRepository,
      MatchOfficialRepository officialRepository,
      TournamentRepository tournamentRepository,
      TournamentService tournamentService,
      CricketScoringEngine engine,
      ObjectMapper objectMapper,
      LiveScoreService liveScoreService,
      StandingsService standingsService,
      MatchWebSocketHandler webSocketHandler,
      BracketService bracketService,
      PlayerService playerService,
      OrganizationService organizationService,
      MatchRulesService matchRulesService,
      PlayingXiService playingXiService,
      @Lazy MatchService matchService) {
    this.matchRepository = matchRepository;
    this.eventRepository = eventRepository;
    this.officialRepository = officialRepository;
    this.tournamentRepository = tournamentRepository;
    this.tournamentService = tournamentService;
    this.engine = engine;
    this.objectMapper = objectMapper;
    this.liveScoreService = liveScoreService;
    this.standingsService = standingsService;
    this.webSocketHandler = webSocketHandler;
    this.bracketService = bracketService;
    this.playerService = playerService;
    this.organizationService = organizationService;
    this.matchRulesService = matchRulesService;
    this.playingXiService = playingXiService;
    this.matchService = matchService;
  }

  @EventListener(ApplicationReadyEvent.class)
  @Transactional
  public void backfillLegacyFinalizedMatches() {
    for (MatchEntity match :
        matchRepository.findByStatusAndFinalizedAtIsNull(MatchStatus.COMPLETED)) {
      match.setFinalizedAt(Instant.now());
      matchRepository.save(match);
    }
  }

  public CricketMatchState loadOrInitState(MatchEntity match, TournamentEntity tournament) {
    CricketMatchState cached = liveScoreService.getState(match.getId());
    if (cached != null) {
      cached.setSuperOverOnTie(resolveSuperOverOnTie(tournament, match));
      return cached;
    }
    CricketMatchState state =
        engine.initialState(
            match.getId(), match.getHomeTeamId(), match.getAwayTeamId(), tournament.getOversPerInnings());
    state.setSuperOverOnTie(resolveSuperOverOnTie(tournament, match));
    state.setStatus(match.getStatus().name());
    if (match.getTossWinnerTeamId() != null) {
      state.setTossWinnerTeamId(match.getTossWinnerTeamId());
      state.setTossChoice(match.getTossChoice() != null ? match.getTossChoice().name() : null);
    }
    List<MatchEventEntity> events =
        eventRepository.findByMatchIdOrderBySequenceNumAsc(match.getId());
    for (MatchEventEntity event : events) {
      try {
        state = engine.applyEvent(state, event.getEventType(), engine.parsePayload(event.getPayloadJson()));
      } catch (ScoringException e) {
        log.warn(
            "Skipping invalid event {} seq {} for match {}: {}",
            event.getEventType(),
            event.getSequenceNum(),
            match.getId(),
            e.getMessage());
        break;
      }
    }
    liveScoreService.saveState(match.getId(), state);
    return state;
  }

  /** True when replayed scoring state indicates an in-progress match (entity status may lag). */
  public boolean isLiveScoringStatus(MatchEntity match) {
    TournamentEntity tournament = tournamentService.get(match.getTournamentId());
    CricketMatchState state = loadOrInitState(match, tournament);
    return isLiveStateStatus(state.getStatus());
  }

  private static boolean isLiveStateStatus(String status) {
    return status != null
        && Set.of("LIVE", "STOPPED", "INNINGS_BREAK", "SUPER_OVER_BREAK", "RESULT_PENDING")
            .contains(status);
  }

  static boolean resolveSuperOverOnTie(TournamentEntity tournament, MatchEntity match) {
    if (!BracketService.isLeagueOrGroupStage(match)) {
      return true;
    }
    return tournament.isSuperOverOnTie();
  }

  @Transactional
  public CricketMatchState recordToss(Long matchId, Long userId, TossRequest request) {
    requireScorer(matchId, userId);
    playingXiService.requireReadyForToss(matchId);
    MatchEntity match = getMatch(matchId);
    if (match.getFinalizedAt() != null) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Cannot change toss after result is confirmed");
    }
    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("winnerTeamId", request.winnerTeamId());
    payload.put("elected", request.elected().name());
    return applyEvent(match, userId, "match.toss", payload, null);
  }

  @Transactional
  public CricketMatchState startInnings(Long matchId, Long userId, InningsStartRequest request) {
    MatchEntity match = getMatch(matchId);
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    CricketMatchState state = loadOrInitState(match, t);

    int inningsNum;
    if (!state.isMatchStarted() || (state.getInnings() == 0 && !state.isInningsStarted())) {
      inningsNum = 1;
    } else if ("INNINGS_BREAK".equals(state.getStatus())) {
      inningsNum = 2;
    } else if ("SUPER_OVER_BREAK".equals(state.getStatus())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Main innings complete — use super over start after a tie");
    } else {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot start innings in current state");
    }

    playingXiService.requirePlayingXiMember(
        matchId, request.battingTeamId(), request.strikerId(), "Striker");
    playingXiService.requirePlayingXiMember(
        matchId, request.battingTeamId(), request.nonStrikerId(), "Non-striker");
    playingXiService.requirePlayingXiBowler(matchId, request.bowlingTeamId(), request.bowlerId());

    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("inningsNumber", inningsNum);
    payload.put("battingTeamId", request.battingTeamId());
    payload.put("bowlingTeamId", request.bowlingTeamId());
    payload.put("strikerId", request.strikerId());
    payload.put("nonStrikerId", request.nonStrikerId());
    payload.put("bowlerId", request.bowlerId());
    if (request.strikerName() != null) payload.put("strikerName", request.strikerName());
    if (request.nonStrikerName() != null) payload.put("nonStrikerName", request.nonStrikerName());
    if (request.bowlerName() != null) payload.put("bowlerName", request.bowlerName());

    return applyEvent(match, userId, "innings.start", payload, null);
  }

  @Transactional
  public CricketMatchState startSuperOver(Long matchId, Long userId, SuperOverStartRequest request) {
    MatchEntity match = getMatch(matchId);
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    CricketMatchState state = loadOrInitState(match, t);
    if (!"SUPER_OVER_BREAK".equals(state.getStatus()) || !state.isSuperOverRequired()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Super over not available");
    }

    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("battingTeamId", request.battingTeamId());
    payload.put("bowlingTeamId", request.bowlingTeamId());
    payload.put("strikerId", request.strikerId());
    payload.put("nonStrikerId", request.nonStrikerId());
    payload.put("bowlerId", request.bowlerId());
    if (request.strikerName() != null) payload.put("strikerName", request.strikerName());
    if (request.nonStrikerName() != null) payload.put("nonStrikerName", request.nonStrikerName());
    if (request.bowlerName() != null) payload.put("bowlerName", request.bowlerName());
    var nominated = payload.putArray("nominatedBatsmanIds");
    for (Long id : request.nominatedBatsmanIds()) {
      nominated.add(id);
    }
    payload.put("superOverNumber", state.getSuperOverNumber());
    payload.put("superOverHalf", state.getSuperOverHalf() == 0 ? 1 : 2);

    return applyEvent(match, userId, "superover.start", payload, null);
  }

  @Transactional
  public CricketMatchState submitBall(Long matchId, Long userId, BallRequest request) {
    MatchEntity match = getMatch(matchId);
    if (request.clientEventId() != null) {
      var existing = eventRepository.findByMatchIdAndClientEventId(matchId, request.clientEventId());
      if (existing.isPresent()) {
        TournamentEntity t = tournamentService.get(match.getTournamentId());
        return loadOrInitState(match, t);
      }
    }

    TournamentEntity t = tournamentService.get(match.getTournamentId());
    CricketMatchState current = loadOrInitState(match, t);
    if (request.newBatsmanId() != null) {
      playingXiService.requireEligibleReplacementBatsman(
          matchId, current.getBattingTeamId(), request.newBatsmanId());
    }
    if (request.bowlerId() != null) {
      playingXiService.requirePlayingXiBowler(
          matchId, current.getBowlingTeamId(), request.bowlerId());
    }

    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("runsOffBat", request.runsOffBat());
    ObjectNode extras = payload.putObject("extras");
    extras.put("type", request.extras().type());
    extras.put("runs", request.extras().runs());
    payload.put("isLegalDelivery", request.isLegalDelivery());
    if (request.wicket() != null) {
      ObjectNode wicket = payload.putObject("wicket");
      wicket.put("type", request.wicket().type());
      if (request.wicket().fielderId() != null) {
        wicket.put("fielderId", request.wicket().fielderId());
      }
      if (request.wicket().fielderName() != null) {
        wicket.put("fielderName", request.wicket().fielderName());
      }
      if (request.wicketPlayerOutId() != null) {
        payload.put("wicketPlayerOutId", request.wicketPlayerOutId());
      }
      if (request.newBatsmanId() != null) {
        payload.put("newBatsmanId", request.newBatsmanId());
        if (request.newBatsmanName() != null) {
          payload.put("newBatsmanName", request.newBatsmanName());
        }
      }
    }
    if (request.bowlerId() != null) {
      payload.put("bowlerId", request.bowlerId());
      if (request.bowlerName() != null) {
        payload.put("bowlerName", request.bowlerName());
      }
    }

    return applyEvent(match, userId, "ball.bowled", payload, request.clientEventId());
  }

  @Transactional
  public CricketMatchState retireBatsman(Long matchId, Long userId, RetireBatsmanRequest request) {
    MatchEntity match = getMatch(matchId);
    if (request.clientEventId() != null) {
      var existing = eventRepository.findByMatchIdAndClientEventId(matchId, request.clientEventId());
      if (existing.isPresent()) {
        TournamentEntity t = tournamentService.get(match.getTournamentId());
        return loadOrInitState(match, t);
      }
    }

    TournamentEntity t = tournamentService.get(match.getTournamentId());
    CricketMatchState current = loadOrInitState(match, t);
    playingXiService.requireEligibleReplacementBatsman(
        matchId, current.getBattingTeamId(), request.newBatsmanId());

    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("type", request.type());
    payload.put("wicketPlayerOutId", request.wicketPlayerOutId());
    payload.put("newBatsmanId", request.newBatsmanId());
    if (request.newBatsmanName() != null) {
      payload.put("newBatsmanName", request.newBatsmanName());
    }
    return applyEvent(match, userId, "batsman.retire", payload, request.clientEventId());
  }

  public void previewCelebration(Long matchId, Long userId, CelebrationPreviewRequest request) {
    requireScorer(matchId, userId);
    String wicketType = request.wicketType();
    String variant =
        wicketType != null && !wicketType.isBlank()
            ? CricketBallLabelUtils.celebrationVariant(wicketType)
            : request.variant();
    webSocketHandler.broadcastCelebration(
        matchId, variant, request.label(), wicketType, request.previewId());
  }

  @Transactional
  public CricketMatchState selectBowler(Long matchId, Long userId, BowlerSelectRequest request) {
    MatchEntity match = getMatch(matchId);
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    CricketMatchState current = loadOrInitState(match, t);
    playingXiService.requirePlayingXiBowler(
        matchId, current.getBowlingTeamId(), request.bowlerId());

    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("bowlerId", request.bowlerId());
    if (request.bowlerName() != null) {
      payload.put("bowlerName", request.bowlerName());
    }
    return applyEvent(match, userId, "bowler.select", payload, null);
  }

  @Transactional
  public CricketMatchState applyRain(Long matchId, Long userId, RainInterruptionRequest request) {
    MatchEntity match = getMatch(matchId);
    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("reducedOvers", request.reducedOvers());
    if (request.note() != null) {
      payload.put("note", request.note());
    }
    return applyEvent(match, userId, "match.rain", payload, null);
  }

  @Transactional
  public CricketMatchState pauseMatch(Long matchId, Long userId, MatchPauseRequest request) {
    MatchEntity match = getMatch(matchId);
    ObjectNode payload = objectMapper.createObjectNode();
    payload.put("reason", request.reason().trim());
    return applyEvent(match, userId, "match.pause", payload, null);
  }

  @Transactional
  public CricketMatchState resumeMatch(Long matchId, Long userId) {
    MatchEntity match = getMatch(matchId);
    return applyEvent(match, userId, "match.resume", objectMapper.createObjectNode(), null);
  }

  @Transactional
  public CricketMatchState abandonMatch(Long matchId, Long userId, MatchAbandonRequest request) {
    MatchEntity match = getMatch(matchId);
    ObjectNode payload = objectMapper.createObjectNode();
    if (request.reason() != null && !request.reason().isBlank()) {
      payload.put("reason", request.reason().trim());
    }
    return applyEvent(match, userId, "match.abandon", payload, null);
  }

  @Transactional
  public CricketMatchState editScorecard(Long matchId, Long userId, ScoreEditRequest request) {
    MatchEntity match = getMatch(matchId);
    ObjectNode payload = objectMapper.createObjectNode();
    if (request.innings1Runs() != null) payload.put("innings1Runs", request.innings1Runs());
    if (request.innings1Wickets() != null) payload.put("innings1Wickets", request.innings1Wickets());
    if (request.innings1Overs() != null) payload.put("innings1Overs", request.innings1Overs());
    if (request.innings1Balls() != null) payload.put("innings1Balls", request.innings1Balls());
    if (request.innings2Runs() != null) payload.put("innings2Runs", request.innings2Runs());
    if (request.innings2Wickets() != null) payload.put("innings2Wickets", request.innings2Wickets());
    if (request.innings2Overs() != null) payload.put("innings2Overs", request.innings2Overs());
    if (request.innings2Balls() != null) payload.put("innings2Balls", request.innings2Balls());
    return applyEvent(match, userId, "match.score.edit", payload, null);
  }

  @Transactional
  public CricketMatchState undoLastEvent(Long matchId, Long userId) {
    MatchEntity match = getMatch(matchId);
    if (match.getFinalizedAt() != null) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Result is confirmed — void the result to make changes");
    }
    if (match.getMotmPlayerId() != null) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Cannot undo after player of the match is selected");
    }
    MatchEventEntity last =
        eventRepository
            .findTopByMatchIdOrderBySequenceNumDesc(matchId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No events to undo"));
    if (!UNDOABLE_EVENT_TYPES.contains(last.getEventType())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "This event type cannot be undone: " + last.getEventType());
    }
    eventRepository.delete(last);
    return replayFromEvents(match, userId);
  }

  private CricketMatchState replayFromEvents(MatchEntity match, Long userId) {
    liveScoreService.clearState(match.getId());
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    CricketMatchState state =
        engine.initialState(
            match.getId(), match.getHomeTeamId(), match.getAwayTeamId(), t.getOversPerInnings());
    state.setSuperOverOnTie(resolveSuperOverOnTie(t, match));
    state.setStatus("SCHEDULED");
    List<MatchEventEntity> events =
        eventRepository.findByMatchIdOrderBySequenceNumAsc(match.getId());
    for (MatchEventEntity event : events) {
      try {
        state =
            engine.applyEvent(state, event.getEventType(), engine.parsePayload(event.getPayloadJson()));
      } catch (ScoringException e) {
        throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST, "Undo failed while replaying the match: " + e.getMessage());
      }
    }

    match.setStatus(mapStatus(state.getStatus()));
    syncMatchResult(match, state);
    syncTossFromState(match, state);
    if (!"COMPLETED".equals(state.getStatus()) && !"RESULT_PENDING".equals(state.getStatus())) {
      match.setWinnerTeamId(null);
      match.setResultType(null);
      match.setMargin(null);
      match.setMarginUnit(null);
      match.setMotmPlayerId(null);
    }
    match.setFinalizedAt(null);
    matchRepository.save(match);

    liveScoreService.saveState(match.getId(), state);
    webSocketHandler.broadcast(match.getId(), state);
    broadcastFeedResyncAfterReplay(match.getId(), state);
    return state;
  }

  private void broadcastFeedResyncAfterReplay(Long matchId, CricketMatchState state) {
    eventRepository
        .findTopByMatchIdOrderBySequenceNumDesc(matchId)
        .ifPresent(
            last ->
                webSocketHandler.broadcastFeedResync(
                    matchId, last.getSequenceNum(), Math.max(1, state.getInnings())));
  }

  private CricketMatchState applyEvent(
      MatchEntity match, Long userId, String eventType, JsonNode payload, String clientEventId) {
    if (match.getFinalizedAt() != null) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Match is complete — scorecard cannot be edited");
    }
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    CricketMatchState state = loadOrInitState(match, t);
    try {
      state = engine.applyEvent(state, eventType, payload);
    } catch (ScoringException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    long seq =
        eventRepository
            .findTopByMatchIdOrderBySequenceNumDesc(match.getId())
            .map(e -> e.getSequenceNum() + 1)
            .orElse(1L);

    MatchEventEntity event = new MatchEventEntity();
    event.setMatchId(match.getId());
    event.setSequenceNum(seq);
    event.setEventType(eventType);
    event.setCreatedBy(userId);
    event.setClientEventId(clientEventId);
    try {
      event.setPayloadJson(objectMapper.writeValueAsString(payload));
    } catch (JsonProcessingException e) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Payload error");
    }
    eventRepository.save(event);

    if ("ball.bowled".equals(eventType) || "batsman.retire".equals(eventType)) {
      broadcastScoringFeedEvent(match.getId(), seq, payload, state, eventType);
      broadcastMilestoneIfAny(match.getId());
    }
    if ("innings.start".equals(eventType)) {
      webSocketHandler.broadcastFeedResync(
          match.getId(), seq, payload.path("inningsNumber").asInt(1));
    }

    match.setStatus(mapStatus(state.getStatus()));
    syncMatchResult(match, state);
    if ("LIVE".equals(state.getStatus())) {
      match.setStatus(MatchStatus.LIVE);
      if (t.getStatus() != TournamentStatus.LIVE) {
        t.setStatus(TournamentStatus.LIVE);
        tournamentRepository.save(t);
      }
    } else if ("INNINGS_BREAK".equals(state.getStatus())) {
      match.setStatus(MatchStatus.INNINGS_BREAK);
    } else if ("SUPER_OVER_BREAK".equals(state.getStatus())) {
      match.setStatus(MatchStatus.SUPER_OVER_BREAK);
      match.setWinnerTeamId(null);
      match.setResultType(null);
      match.setMargin(null);
      match.setMarginUnit(null);
    } else if ("RESULT_PENDING".equals(state.getStatus())) {
      match.setStatus(MatchStatus.RESULT_PENDING);
    } else if ("STOPPED".equals(state.getStatus())) {
      match.setStatus(MatchStatus.STOPPED);
    }
    if ("match.abandon".equals(eventType)) {
      match.setStatus(MatchStatus.RESULT_PENDING);
    }
    if ("match.toss".equals(eventType)) {
      syncTossFromState(match, state);
    }
    matchRepository.save(match);

    liveScoreService.saveState(match.getId(), state);
    webSocketHandler.broadcast(match.getId(), state);
    return state;
  }

  @Transactional
  public CricketMatchState finalizeMatch(Long matchId, Long userId) {
    requireScorer(matchId, userId);
    MatchEntity match = getMatch(matchId);
    if (match.getFinalizedAt() != null) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Result already confirmed");
    }
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    CricketMatchState state = loadOrInitState(match, t);
    if (!"RESULT_PENDING".equals(state.getStatus())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Match is not awaiting confirmation");
    }

    state.setStatus("COMPLETED");
    match.setStatus(MatchStatus.COMPLETED);
    match.setFinalizedAt(Instant.now());
    syncMatchResult(match, state);
    matchRepository.save(match);

    try {
      applyMatchSideEffects(match, state);
    } catch (Exception e) {
      log.error("Side-effect failure after match {} finalized (standings/bracket/stats) — match is COMPLETED, side effect will need retry", match.getId(), e);
    }
    try {
      matchService.autoAssignManOfTheMatch(match, state);
    } catch (Exception e) {
      log.error("Man-of-the-match auto-assign failed for match {} — non-fatal", match.getId(), e);
    }

    liveScoreService.saveState(match.getId(), state);
    webSocketHandler.broadcast(match.getId(), state);
    return state;
  }

  @Transactional
  public CricketMatchState voidMatchResult(Long matchId, Long userId) {
    return voidMatchResult(matchId, userId, false);
  }

  @Transactional
  public CricketMatchState voidMatchResult(Long matchId, Long userId, boolean force) {
    MatchEntity match = getMatch(matchId);
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    requireVoidAccess(t.getOrgId(), matchId, userId);
    if (force && !organizationService.isAdmin(t.getOrgId(), userId)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Only organization admins can force void a knockout result");
    }
    if (match.getFinalizedAt() == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Match result is not confirmed yet");
    }

    CricketMatchState state = loadOrInitState(match, t);
    Set<Long> playerIds = new HashSet<>(state.getPlayerStats().keySet());
    if (match.getMotmPlayerId() != null) {
      playerIds.add(match.getMotmPlayerId());
      match.setMotmPlayerId(null);
    }
    bracketService.revertAdvancement(match, force);

    match.setFinalizedAt(null);
    match.setStatus(MatchStatus.RESULT_PENDING);
    state.setStatus("RESULT_PENDING");
    matchRepository.save(match);

    playerService.recomputeCareerStatsForPlayers(
        playerIds, m -> loadOrInitState(m, tournamentService.get(m.getTournamentId())));

    if (matchRulesService.countsForStandings(match, t) && BracketService.isLeagueOrGroupStage(match)) {
      standingsService.recomputeFromFinalizedMatches(
          match.getTournamentId(),
          m -> loadOrInitState(m, tournamentService.get(m.getTournamentId())));
    }

    liveScoreService.saveState(match.getId(), state);
    webSocketHandler.broadcast(match.getId(), state);
    return state;
  }

  private void requireVoidAccess(Long orgId, Long matchId, Long userId) {
    if (organizationService.isAdmin(orgId, userId)) {
      return;
    }
    requireScorer(matchId, userId);
  }

  private void requireScorer(Long matchId, Long userId) {
    if (userId == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in required");
    }
    if (officialRepository.existsByMatchIdAndUserId(matchId, userId)) {
      return;
    }
    MatchEntity match =
        matchRepository
            .findById(matchId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    if (organizationService.isAdmin(t.getOrgId(), userId)) {
      return;
    }
    throw new ResponseStatusException(HttpStatus.FORBIDDEN, MatchService.SCORER_ACCESS_DENIED);
  }

  private void applyMatchSideEffects(MatchEntity match, CricketMatchState state) {
    TournamentEntity tournament = tournamentService.get(match.getTournamentId());
    if (matchRulesService.countsForStandings(match, tournament)) {
      if (BracketService.isLeagueOrGroupStage(match)) {
        standingsService.updateAfterMatch(match, state);
      } else {
        playerService.updateCareerStatsAfterMatch(match, state);
      }
      if (matchRulesService.countsForBracket(match, tournament)) {
        bracketService.advanceWinnerIfBracket(match);
      }
    } else {
      playerService.updateCareerStatsAfterMatch(match, state);
    }
  }

  private static void syncTossFromState(MatchEntity match, CricketMatchState state) {
    if (state.getTossWinnerTeamId() != null) {
      match.setTossWinnerTeamId(state.getTossWinnerTeamId());
      match.setTossChoice(
          state.getTossChoice() != null ? TossChoice.valueOf(state.getTossChoice()) : null);
    } else {
      match.setTossWinnerTeamId(null);
      match.setTossChoice(null);
    }
  }

  private static void syncMatchResult(MatchEntity match, CricketMatchState state) {
    if ("RESULT_PENDING".equals(state.getStatus()) || "COMPLETED".equals(state.getStatus())) {
      match.setWinnerTeamId(state.getWinnerTeamId());
      match.setResultType(state.getResultType());
      match.setMargin(state.getMargin());
      match.setMarginUnit(state.getMarginUnit());
    }
  }

  private MatchStatus mapStatus(String status) {
    return switch (status) {
      case "LIVE" -> MatchStatus.LIVE;
      case "INNINGS_BREAK" -> MatchStatus.INNINGS_BREAK;
      case "SUPER_OVER_BREAK" -> MatchStatus.SUPER_OVER_BREAK;
      case "RESULT_PENDING" -> MatchStatus.RESULT_PENDING;
      case "STOPPED" -> MatchStatus.STOPPED;
      case "COMPLETED" -> MatchStatus.COMPLETED;
      default -> MatchStatus.SCHEDULED;
    };
  }

  public CricketMatchState getScoreboard(Long matchId) {
    MatchEntity match = getMatch(matchId);
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    return loadOrInitState(match, t);
  }

  private MatchEntity getMatch(Long matchId) {
    return matchRepository
        .findById(matchId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
  }

  private void broadcastScoringFeedEvent(
      Long matchId, long sequenceNum, JsonNode payload, CricketMatchState state, String eventType) {
    BallFeedEntry entry = BallFeedEntryBuilder.fromEvent(payload, sequenceNum, eventType);
    int overNumber = BallFeedEntryBuilder.overNumberAfterEvent(state);
    String wicketType = null;
    if ("batsman.retire".equals(eventType)) {
      wicketType = payload.path("type").asText(null);
    } else {
      JsonNode wicket = payload.get("wicket");
      if (wicket != null && !wicket.isNull()) {
        wicketType = wicket.path("type").asText(null);
      }
    }
    int runsInOver = entry.totalRuns();
    webSocketHandler.broadcastBallFeedUpdate(
        matchId, sequenceNum, entry, state.getInnings(), overNumber, runsInOver, wicketType);
  }

  private void broadcastMilestoneIfAny(Long matchId) {
    List<MatchEventEntity> events = eventRepository.findByMatchIdOrderBySequenceNumAsc(matchId);
    CricketMilestoneDetector.detect(events, engine)
        .ifPresent(
            milestone ->
                webSocketHandler.broadcastCelebration(
                    matchId,
                    milestone.variant(),
                    milestone.title(),
                    null,
                    "milestone-" + matchId + "-" + events.size()));
  }
}
