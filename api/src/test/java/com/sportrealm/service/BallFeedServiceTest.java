package com.sportrealm.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEventEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.dto.BallFeedResponse;
import com.sportrealm.repository.MatchEventRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.sport.cricket.CricketScoringEngine;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BallFeedServiceTest {

  private static final long HOME = 10L;
  private static final long AWAY = 20L;

  @Mock private MatchEventRepository eventRepository;
  @Mock private TeamRepository teamRepository;

  private final ObjectMapper mapper = new ObjectMapper();
  private BallFeedService ballFeedService;

  @BeforeEach
  void setUp() {
    ballFeedService =
        new BallFeedService(eventRepository, new CricketScoringEngine(mapper), teamRepository);
  }

  @Test
  void ballFeedSurvivesPauseAndAbandonEvents() {
    MatchEntity match = new MatchEntity();
    match.setId(99L);
    match.setTournamentId(1L);
    match.setHomeTeamId(HOME);
    match.setAwayTeamId(AWAY);

    when(eventRepository.findByMatchIdOrderBySequenceNumAsc(99L))
        .thenReturn(
            List.of(
                event(1, "match.toss", tossPayload()),
                event(2, "innings.start", inningsStartPayload()),
                event(3, "ball.bowled", ballPayload(4)),
                event(4, "ball.bowled", ballPayload(1)),
                event(5, "match.pause", pausePayload()),
                event(6, "match.abandon", abandonPayload())));
    when(teamRepository.findById(HOME)).thenReturn(Optional.of(team(HOME, "Home XI")));

    BallFeedResponse feed = ballFeedService.getBallFeed(match, 1, 0, 5, true);

    assertEquals(1, feed.innings());
    assertEquals(HOME, feed.battingTeamId());
    assertEquals(1, feed.totalOvers());
    assertFalse(feed.overs().isEmpty());
    assertEquals(2, feed.overs().get(0).balls().size());
    assertEquals(4, feed.latestSequence());
  }

  @Test
  void ballFeedLatestWindowReturnsLastFiveOvers() {
    MatchEntity match = new MatchEntity();
    match.setId(100L);
    match.setTournamentId(1L);
    match.setHomeTeamId(HOME);
    match.setAwayTeamId(AWAY);

    MatchEventEntity[] events = new MatchEventEntity[2 + 42];
    int seq = 1;
    events[0] = event(seq++, "match.toss", tossPayload());
    events[1] = event(seq++, "innings.start", inningsStartPayload());
    for (int i = 0; i < 42; i++) {
      events[2 + i] = event(seq++, "ball.bowled", ballPayload(1));
    }
    when(eventRepository.findByMatchIdOrderBySequenceNumAsc(100L)).thenReturn(List.of(events));
    when(teamRepository.findById(HOME)).thenReturn(Optional.of(team(HOME, "Home XI")));

    BallFeedResponse feed = ballFeedService.getBallFeed(match, 1, 0, 5, true);

    assertEquals(7, feed.totalOvers());
    assertEquals(5, feed.overs().size());
    assertTrue(feed.hasMoreBefore());
    assertEquals(3, feed.overs().get(0).overNumber());
    assertEquals(7, feed.overs().get(4).overNumber());
  }

  private MatchEventEntity event(long sequence, String type, ObjectNode payload) {
    MatchEventEntity entity = new MatchEventEntity();
    entity.setMatchId(99L);
    entity.setSequenceNum(sequence);
    entity.setEventType(type);
    entity.setPayloadJson(payload.toString());
    return entity;
  }

  private ObjectNode tossPayload() {
    ObjectNode toss = mapper.createObjectNode();
    toss.put("winnerTeamId", HOME);
    toss.put("elected", "BAT");
    return toss;
  }

  private ObjectNode inningsStartPayload() {
    ObjectNode inn = mapper.createObjectNode();
    inn.put("inningsNumber", 1);
    inn.put("battingTeamId", HOME);
    inn.put("bowlingTeamId", AWAY);
    inn.put("strikerId", 1L);
    inn.put("nonStrikerId", 2L);
    inn.put("bowlerId", 3L);
    return inn;
  }

  private ObjectNode ballPayload(int runs) {
    ObjectNode ball = mapper.createObjectNode();
    ball.put("runsOffBat", runs);
    ball.put("isLegalDelivery", true);
    ObjectNode extras = ball.putObject("extras");
    extras.put("type", "NONE");
    extras.put("runs", 0);
    return ball;
  }

  private ObjectNode pausePayload() {
    ObjectNode pause = mapper.createObjectNode();
    pause.put("reason", "Rain");
    return pause;
  }

  private ObjectNode abandonPayload() {
    ObjectNode abandon = mapper.createObjectNode();
    abandon.put("reason", "Abandoned");
    return abandon;
  }

  private TeamEntity team(long id, String name) {
    TeamEntity team = new TeamEntity();
    team.setId(id);
    team.setName(name);
    return team;
  }
}
