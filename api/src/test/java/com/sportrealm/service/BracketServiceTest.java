package com.sportrealm.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.repository.MatchEventRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class BracketServiceTest {

  @Mock private MatchRepository matchRepository;
  @Mock private MatchEventRepository eventRepository;
  @Mock private TournamentTeamRepository tournamentTeamRepository;
  @Mock private TeamRepository teamRepository;
  @Mock private TournamentService tournamentService;
  @Mock private OrganizationService organizationService;
  @Mock private StandingsService standingsService;
  @Mock private NotificationService notificationService;

  @InjectMocks private BracketService bracketService;

  private MatchEntity completed;
  private MatchEntity next;

  @BeforeEach
  void setUp() {
    completed = new MatchEntity();
    completed.setId(1L);
    completed.setWinnerTeamId(10L);
    completed.setNextMatchId(2L);
    completed.setNextMatchSlot(BracketService.SLOT_HOME);

    next = new MatchEntity();
    next.setId(2L);
    next.setStatus(MatchStatus.LIVE);
    next.setHomeTeamId(10L);
  }

  @Test
  void revertAdvancement_blocksWhenNextMatchStartedWithoutForce() {
    when(matchRepository.findById(2L)).thenReturn(Optional.of(next));

    assertThrows(
        ResponseStatusException.class, () -> bracketService.revertAdvancement(completed, false));
    verify(matchRepository, never()).save(next);
  }

  @Test
  void revertAdvancement_forceClearsSlotWhenNextMatchLive() {
    when(matchRepository.findById(2L)).thenReturn(Optional.of(next));

    assertDoesNotThrow(() -> bracketService.revertAdvancement(completed, true));

    ArgumentCaptor<MatchEntity> captor = ArgumentCaptor.forClass(MatchEntity.class);
    verify(matchRepository).save(captor.capture());
    assertEquals(null, captor.getValue().getHomeTeamId());
  }

  @Test
  void revertAdvancement_forceBlocksWhenNextMatchFinalized() {
    next.setFinalizedAt(java.time.Instant.now());
    when(matchRepository.findById(2L)).thenReturn(Optional.of(next));

    assertThrows(
        ResponseStatusException.class, () -> bracketService.revertAdvancement(completed, true));
    verify(matchRepository, never()).save(next);
  }
}
