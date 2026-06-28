package com.sportrealm.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.MatchPlayingXiEntity;
import com.sportrealm.dto.PlayerResponse;
import com.sportrealm.dto.PlayingXiStatusResponse;
import com.sportrealm.dto.SetPlayingXiRequest;
import com.sportrealm.repository.MatchPlayingXiRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.sport.cricket.CricketMatchState;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class PlayingXiServiceTest {

  @Mock private MatchPlayingXiRepository xiRepository;
  @Mock private MatchRepository matchRepository;
  @Mock private PlayerService playerService;

  @InjectMocks private PlayingXiService playingXiService;

  @Test
  void getStatus_readyForTossWhenBothTeamsHaveEleven() {
    MatchEntity match = scheduledMatch();
    when(matchRepository.findById(1L)).thenReturn(Optional.of(match));
    when(xiRepository.findByMatchIdAndTeamIdOrderByPlayerIdAsc(1L, 10L))
        .thenReturn(rows(10L, 1L, 11));
    when(xiRepository.findByMatchIdAndTeamIdOrderByPlayerIdAsc(1L, 20L))
        .thenReturn(rows(20L, 101L, 11));

    PlayingXiStatusResponse status = playingXiService.getStatus(1L);

    assertTrue(status.homeConfirmed());
    assertTrue(status.awayConfirmed());
    assertTrue(status.readyForToss());
  }

  @Test
  void requireReadyForToss_rejectsWhenIncomplete() {
    MatchEntity match = scheduledMatch();
    when(matchRepository.findById(1L)).thenReturn(Optional.of(match));
    when(xiRepository.findByMatchIdAndTeamIdOrderByPlayerIdAsc(1L, 10L)).thenReturn(List.of());
    when(xiRepository.findByMatchIdAndTeamIdOrderByPlayerIdAsc(1L, 20L)).thenReturn(List.of());

    assertThrows(ResponseStatusException.class, () -> playingXiService.requireReadyForToss(1L));
  }

  @Test
  void save_persistsElevenPlayersFromSquad() {
    MatchEntity match = scheduledMatch();
    CricketMatchState state = new CricketMatchState();
    List<Long> ids = LongStream.rangeClosed(1, 11).boxed().toList();
    when(matchRepository.findById(1L)).thenReturn(Optional.of(match));
    when(playerService.lineupFromTeamMembers(10L))
        .thenReturn(
            ids.stream()
                .map(
                    id ->
                        new PlayerResponse(
                            id, null, "P" + id, null, null, null, null, null, null, null, null, null))
                .toList());
    when(xiRepository.findByMatchIdAndTeamIdOrderByPlayerIdAsc(1L, 20L)).thenReturn(List.of());
    when(xiRepository.findByMatchIdAndTeamIdOrderByPlayerIdAsc(1L, 10L))
        .thenReturn(rows(10L, 1L, 11));

    PlayingXiStatusResponse afterSave =
        playingXiService.save(1L, new SetPlayingXiRequest(10L, ids), state);

    verify(xiRepository).deleteByMatchIdAndTeamId(1L, 10L);
    verify(xiRepository, org.mockito.Mockito.times(11)).save(any(MatchPlayingXiEntity.class));
    assertFalse(afterSave.readyForToss());
  }

  @Test
  void save_rejectsPlayerAlreadyInOtherTeamXi() {
    MatchEntity match = scheduledMatch();
    CricketMatchState state = new CricketMatchState();
    List<Long> homeIds = LongStream.rangeClosed(1, 11).boxed().toList();
    List<Long> awayIds = LongStream.rangeClosed(1, 11).boxed().toList();
    when(matchRepository.findById(1L)).thenReturn(Optional.of(match));
    when(playerService.lineupFromTeamMembers(20L))
        .thenReturn(
            awayIds.stream()
                .map(
                    id ->
                        new PlayerResponse(
                            id, null, "P" + id, null, null, null, null, null, null, null, null, null))
                .toList());
    when(xiRepository.findByMatchIdAndTeamIdOrderByPlayerIdAsc(1L, 10L))
        .thenReturn(rows(10L, 1L, 11));

    assertThrows(
        ResponseStatusException.class,
        () -> playingXiService.save(1L, new SetPlayingXiRequest(20L, awayIds), state));
  }

  private static MatchEntity scheduledMatch() {
    MatchEntity match = new MatchEntity();
    match.setId(1L);
    match.setHomeTeamId(10L);
    match.setAwayTeamId(20L);
    match.setStatus(MatchStatus.SCHEDULED);
    return match;
  }

  private static List<MatchPlayingXiEntity> rows(long teamId, long startPlayerId, int count) {
    return LongStream.range(0, count)
        .mapToObj(
            i -> {
              MatchPlayingXiEntity row = new MatchPlayingXiEntity();
              row.setMatchId(1L);
              row.setTeamId(teamId);
              row.setPlayerId(startPlayerId + i);
              return row;
            })
        .toList();
  }
}
