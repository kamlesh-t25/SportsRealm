package com.sportrealm.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.MatchEntity.TossChoice;
import com.sportrealm.domain.MatchEventEntity;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.repository.MatchEventRepository;
import com.sportrealm.repository.MatchOfficialRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.sport.cricket.CricketMatchState;
import com.sportrealm.sport.cricket.CricketScoringEngine;
import com.sportrealm.websocket.MatchWebSocketHandler;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ScoringServiceUndoTest {

  @Mock private MatchRepository matchRepository;
  @Mock private MatchEventRepository eventRepository;
  @Mock private MatchOfficialRepository officialRepository;
  @Mock private TournamentRepository tournamentRepository;
  @Mock private TournamentService tournamentService;
  @Mock private CricketScoringEngine engine;
  @Mock private LiveScoreService liveScoreService;
  @Mock private StandingsService standingsService;
  @Mock private MatchWebSocketHandler webSocketHandler;
  @Mock private BracketService bracketService;
  @Mock private PlayerService playerService;
  @Mock private OrganizationService organizationService;
  @Mock private PlayingXiService playingXiService;
  @Mock private MatchService matchService;

  private final MatchRulesService matchRulesService = new MatchRulesService();
  private ScoringService scoringService;

  private ObjectMapper objectMapper = new ObjectMapper();
  private MatchEntity match;
  private TournamentEntity tournament;

  @BeforeEach
  void setUp() throws Exception {
    scoringService =
        new ScoringService(
            matchRepository,
            eventRepository,
            officialRepository,
            tournamentRepository,
            tournamentService,
            new CricketScoringEngine(objectMapper),
            objectMapper,
            liveScoreService,
            standingsService,
            webSocketHandler,
            bracketService,
            playerService,
            organizationService,
            matchRulesService,
            playingXiService,
            matchService);

    match = new MatchEntity();
    match.setId(1L);
    match.setTournamentId(5L);
    match.setHomeTeamId(100L);
    match.setAwayTeamId(200L);
    match.setTossWinnerTeamId(100L);
    match.setTossChoice(TossChoice.BAT);
    match.setStatus(MatchStatus.SCHEDULED);

    tournament = new TournamentEntity();
    tournament.setId(5L);
    tournament.setOversPerInnings(20);
  }

  @Test
  void undoLastEvent_clearsTossWhenTossEventRemoved() throws Exception {
    MatchEventEntity tossEvent = new MatchEventEntity();
    tossEvent.setEventType("match.toss");
    tossEvent.setSequenceNum(1L);
    tossEvent.setPayloadJson("{\"winnerTeamId\":100,\"elected\":\"BAT\"}");

    when(matchRepository.findById(1L)).thenReturn(Optional.of(match));
    when(eventRepository.findTopByMatchIdOrderBySequenceNumDesc(1L))
        .thenReturn(Optional.of(tossEvent));
    when(tournamentService.get(5L)).thenReturn(tournament);
    when(eventRepository.findByMatchIdOrderBySequenceNumAsc(1L)).thenReturn(List.of());

    CricketMatchState state =
        scoringService.undoLastEvent(1L, 99L);

    verify(eventRepository).delete(tossEvent);
    assertNull(match.getTossWinnerTeamId());
    assertNull(match.getTossChoice());
    assertEquals("SCHEDULED", state.getStatus());
  }
}
