package com.sportrealm.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.when;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.MatchOfficialEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.dto.MatchSummaryResponse;
import com.sportrealm.repository.MatchOfficialRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.TeamMemberRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.UserRepository;
import com.sportrealm.sport.cricket.CricketMatchState;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MatchServiceListSummariesTest {

  @Mock private MatchRepository matchRepository;
  @Mock private MatchOfficialRepository officialRepository;
  @Mock private TeamRepository teamRepository;
  @Mock private TournamentService tournamentService;
  @Mock private OrganizationService organizationService;
  @Mock private ScoringService scoringService;
  @Mock private LiveScoreService liveScoreService;
  @Mock private PlayerRepository playerRepository;
  @Mock private PlayerService playerService;
  @Mock private TeamMemberRepository teamMemberRepository;
  @Mock private TournamentRepository tournamentRepository;
  @Mock private ScorecardService scorecardService;
  @Mock private NotificationService notificationService;
  @Mock private UserRepository userRepository;
  @Mock private MatchRulesService matchRulesService;

  @InjectMocks private MatchService matchService;

  private MatchEntity publicLiveMatch;
  private MatchEntity draftLiveMatch;
  private TournamentEntity publishedTournament;
  private TournamentEntity draftTournament;

  @BeforeEach
  void setUp() {
    publishedTournament = new TournamentEntity();
    publishedTournament.setId(1L);
    publishedTournament.setName("Published Cup");
    publishedTournament.setStatus(TournamentStatus.LIVE);
    publishedTournament.setOversPerInnings(20);

    draftTournament = new TournamentEntity();
    draftTournament.setId(2L);
    draftTournament.setName("Draft League");
    draftTournament.setStatus(TournamentStatus.DRAFT);
    draftTournament.setOversPerInnings(20);

    publicLiveMatch = liveMatch(10L, publishedTournament.getId(), MatchStatus.LIVE);
    draftLiveMatch = liveMatch(20L, draftTournament.getId(), MatchStatus.LIVE);

    TeamEntity home = team(100L, "Home");
    TeamEntity away = team(101L, "Away");
    when(teamRepository.findById(100L)).thenReturn(Optional.of(home));
    when(teamRepository.findById(101L)).thenReturn(Optional.of(away));
    when(tournamentService.get(publishedTournament.getId())).thenReturn(publishedTournament);
    when(tournamentService.get(draftTournament.getId())).thenReturn(draftTournament);
    when(scoringService.loadOrInitState(any(), any())).thenReturn(new CricketMatchState());
    when(teamRepository.findByCreatedByUserIdAndDeletedAtIsNullOrderByNameAsc(any()))
        .thenReturn(List.of());
    when(teamMemberRepository.findByUserIdAndStatusOrderByCreatedAtDesc(any(), any()))
        .thenReturn(List.of());
  }

  @Test
  void listSummaries_livePeriod_includesPublicLiveMatchesWithoutMineFilter() {
    when(matchRepository.findPublicMatches()).thenReturn(List.of(publicLiveMatch));
    when(liveScoreService.getLiveMatchIds()).thenReturn(Set.of());

    List<MatchSummaryResponse> rows = matchService.listSummaries("live", null, false, null);

    assertEquals(1, rows.size());
    assertEquals(10L, rows.get(0).id());
  }

  @Test
  void listSummaries_livePeriod_includesRedisLiveMatchNotInPublicPool() {
    MatchEntity redisOnlyLive = liveMatch(30L, publishedTournament.getId(), MatchStatus.SCHEDULED);
    when(matchRepository.findPublicMatches()).thenReturn(List.of());
    when(liveScoreService.getLiveMatchIds()).thenReturn(Set.of(30L));
    when(matchRepository.findAllById(List.of(30L))).thenReturn(List.of(redisOnlyLive));

    List<MatchSummaryResponse> rows = matchService.listSummaries("live", null, false, null);

    assertEquals(1, rows.size());
    assertEquals(30L, rows.get(0).id());
  }

  @Test
  void listSummaries_mineOnly_includesDraftTournamentLiveMatchForAssignedScorer() {
    MatchOfficialEntity official = new MatchOfficialEntity();
    official.setMatchId(draftLiveMatch.getId());
    official.setUserId(7L);
    when(officialRepository.findByUserId(7L)).thenReturn(List.of(official));
    when(matchRepository.findAllById(anyIterable())).thenReturn(List.of(draftLiveMatch));
    when(liveScoreService.getLiveMatchIds()).thenReturn(Set.of());

    List<MatchSummaryResponse> rows = matchService.listSummaries("live", null, true, 7L);

    assertEquals(1, rows.size());
    assertEquals(20L, rows.get(0).id());
  }

  @Test
  void listSummaries_mineOnly_liveFilterIsAppliedWithinUserMatches() {
    MatchEntity userScheduled =
        liveMatch(40L, publishedTournament.getId(), MatchStatus.SCHEDULED);
    MatchOfficialEntity official = new MatchOfficialEntity();
    official.setMatchId(publicLiveMatch.getId());
    official.setUserId(8L);
    MatchOfficialEntity scheduledOfficial = new MatchOfficialEntity();
    scheduledOfficial.setMatchId(userScheduled.getId());
    scheduledOfficial.setUserId(8L);
    when(officialRepository.findByUserId(8L)).thenReturn(List.of(official, scheduledOfficial));
    when(matchRepository.findAllById(anyIterable()))
        .thenReturn(List.of(publicLiveMatch, userScheduled));
    when(liveScoreService.getLiveMatchIds()).thenReturn(Set.of());

    List<MatchSummaryResponse> rows = matchService.listSummaries("live", null, true, 8L);

    assertEquals(1, rows.size());
    assertEquals(10L, rows.get(0).id());
  }

  @Test
  void listSummaries_upcoming_excludesRedisLiveScheduledMatches() {
    MatchEntity scheduledButLiveInRedis =
        liveMatch(50L, publishedTournament.getId(), MatchStatus.SCHEDULED);
    MatchEntity upcoming = liveMatch(51L, publishedTournament.getId(), MatchStatus.SCHEDULED);
    when(matchRepository.findPublicMatches()).thenReturn(List.of(scheduledButLiveInRedis, upcoming));
    when(liveScoreService.getLiveMatchIds()).thenReturn(Set.of(50L));

    List<MatchSummaryResponse> rows = matchService.listSummaries("upcoming", null, false, null);

    assertEquals(1, rows.size());
    assertEquals(51L, rows.get(0).id());
  }

  @Test
  void listSummaries_livePeriod_includesScheduledMatchWithLiveScoringState() {
    MatchEntity scheduledButLive =
        liveMatch(60L, publishedTournament.getId(), MatchStatus.SCHEDULED);
    when(matchRepository.findPublicMatches()).thenReturn(List.of(scheduledButLive));
    when(liveScoreService.getLiveMatchIds()).thenReturn(Set.of());
    when(scoringService.isLiveScoringStatus(scheduledButLive)).thenReturn(true);

    List<MatchSummaryResponse> rows = matchService.listSummaries("live", null, false, null);

    assertEquals(1, rows.size());
    assertEquals(60L, rows.get(0).id());
  }

  @Test
  void listSummaries_tournamentFilter_skipsDraftTournamentForPublicListing() {
    List<MatchSummaryResponse> rows =
        matchService.listSummaries("all", draftTournament.getId(), false, null);

    assertTrue(rows.isEmpty());
  }

  private static MatchEntity liveMatch(long id, long tournamentId, MatchStatus status) {
    MatchEntity match = new MatchEntity();
    match.setId(id);
    match.setTournamentId(tournamentId);
    match.setHomeTeamId(100L);
    match.setAwayTeamId(101L);
    match.setMatchNumber(1);
    match.setStatus(status);
    return match;
  }

  private static TeamEntity team(long id, String name) {
    TeamEntity team = new TeamEntity();
    team.setId(id);
    team.setName(name);
    team.setShortName(name.substring(0, 1));
    return team;
  }
}
