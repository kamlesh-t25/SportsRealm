package com.sportrealm.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.sportrealm.dto.PlayerResponse;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.PlayerEntity;
import com.sportrealm.repository.MatchEventRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.sport.cricket.CricketMatchState;
import com.sportrealm.sport.cricket.CricketScoringEngine;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ScorecardServiceCreaseTest {

  @Mock private MatchEventRepository eventRepository;
  @Mock private TeamRepository teamRepository;
  @Mock private PlayerRepository playerRepository;
  @Mock private PlayerService playerService;
  @Mock private PlayerRoleService playerRoleService;
  @Mock private PlayingXiService playingXiService;

  private ScorecardService scorecardService;

  @BeforeEach
  void setUp() {
    scorecardService =
        new ScorecardService(
            eventRepository,
            new CricketScoringEngine(new com.fasterxml.jackson.databind.ObjectMapper()),
            teamRepository,
            playerRepository,
            playerService,
            playerRoleService,
            playingXiService);
  }

  @Test
  void mergeLiveCrease_listsNewBatsmanBeforeFirstBall() {
    MatchEntity match = new MatchEntity();
    match.setId(170L);
    match.setTournamentId(1L);
    match.setHomeTeamId(10L);
    match.setAwayTeamId(20L);

    when(eventRepository.findByMatchIdOrderBySequenceNumAsc(170L)).thenReturn(List.of());

    CricketMatchState live = new CricketMatchState();
    live.setStatus("LIVE");
    live.setInnings(1);
    live.setInningsStarted(true);
    live.setBattingTeamId(10L);
    live.setBowlingTeamId(20L);
    live.setStrikerId(99L);
    live.setStrikerName("New Batter");
    live.setNonStrikerId(2L);
    live.setNonStrikerName("Partner");
    live.setRuns(42);
    live.setWickets(1);

    when(playerService.lineupFromTeamMembers(10L)).thenReturn(List.of());
    when(playerService.lineupFromTeamMembers(20L)).thenReturn(List.of());
    when(playingXiService.playerIdsForTeam(170L, 10L)).thenReturn(List.of(99L, 2L));

    var response = scorecardService.buildScorecard(match, 20, live);
    assertTrue(
        response.innings().stream()
            .flatMap(i -> i.batters().stream())
            .anyMatch(b -> b.playerId().equals(99L) && b.name().equals("New Batter")),
        "New batter on crease should appear on scorecard before facing a ball");
  }

  @Test
  void yetToBat_listsOnlyPlayingXiMembers() {
    MatchEntity match = new MatchEntity();
    match.setId(170L);
    match.setTournamentId(1L);
    match.setHomeTeamId(10L);
    match.setAwayTeamId(20L);

    when(eventRepository.findByMatchIdOrderBySequenceNumAsc(170L)).thenReturn(List.of());

    CricketMatchState live = new CricketMatchState();
    live.setStatus("LIVE");
    live.setInnings(1);
    live.setInningsStarted(true);
    live.setBattingTeamId(10L);
    live.setBowlingTeamId(20L);
    live.setStrikerId(1L);
    live.setStrikerName("Opener A");
    live.setNonStrikerId(2L);
    live.setNonStrikerName("Opener B");

    when(playerService.lineupFromTeamMembers(10L))
        .thenReturn(
            java.util.stream.LongStream.rangeClosed(1, 11)
                .mapToObj(
                    id ->
                        new PlayerResponse(
                            id, null, "XI Player " + id, null, null, null, null, null, null, null, null, null))
                .collect(java.util.stream.Collectors.collectingAndThen(java.util.stream.Collectors.toList(), list -> {
                  list.add(
                      new PlayerResponse(
                          99L, null, "Kamlesh Takhar", null, null, null, null, null, null, null, null, null));
                  return list;
                })));
    when(playerService.lineupFromTeamMembers(20L)).thenReturn(List.of());
    when(playingXiService.playerIdsForTeam(170L, 10L))
        .thenReturn(List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L));

    var response = scorecardService.buildScorecard(match, 20, live);
    var innings = response.innings().get(0);
    assertFalse(
        innings.yetToBat().contains("Kamlesh Takhar"),
        "Squad players outside the playing XI must not appear in yet to bat");
    assertTrue(
        innings.batters().stream().anyMatch(b -> b.playerId().equals(1L)),
        "Opener on crease should appear in batters");
    assertFalse(
        innings.batters().stream().anyMatch(b -> b.playerId().equals(99L)),
        "Non-XI squad player must not appear in batters when not on crease");
  }
}
