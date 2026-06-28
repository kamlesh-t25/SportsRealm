package com.sportrealm.controller;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.dto.MatchSummaryResponse;
import com.sportrealm.dto.GroupStandingsResponse;
import com.sportrealm.dto.LeaderboardRow;
import com.sportrealm.dto.BallFeedResponse;
import com.sportrealm.dto.MatchDetailResponse;
import com.sportrealm.dto.MatchResponse;
import com.sportrealm.dto.ScoreboardResponse;
import com.sportrealm.dto.PageResponse;
import com.sportrealm.dto.PlayerAwardRow;
import com.sportrealm.dto.PlayerProfileResponse;
import com.sportrealm.dto.PlayerRecentFormRow;
import com.sportrealm.dto.PlayerTournamentStatsRow;
import com.sportrealm.dto.PlayerRolesCatalogResponse;
import com.sportrealm.dto.StandingRow;
import com.sportrealm.dto.TeamPublicProfileResponse;
import com.sportrealm.dto.TournamentResponse;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.service.AuthContext;
import com.sportrealm.service.BallFeedService;
import com.sportrealm.service.MatchService;
import com.sportrealm.service.PlayerRoleService;
import com.sportrealm.service.PlayerService;
import com.sportrealm.service.ScoringService;
import com.sportrealm.service.StandingsService;
import com.sportrealm.service.TeamService;
import com.sportrealm.service.TournamentService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public")
public class PublicController {

  private final MatchRepository matchRepository;
  private final MatchService matchService;
  private final ScoringService scoringService;
  private final TournamentService tournamentService;
  private final StandingsService standingsService;
  private final PlayerService playerService;
  private final PlayerRoleService playerRoleService;
  private final TeamService teamService;
  private final AuthContext authContext;
  private final BallFeedService ballFeedService;

  public PublicController(
      MatchRepository matchRepository,
      MatchService matchService,
      ScoringService scoringService,
      TournamentService tournamentService,
      StandingsService standingsService,
      PlayerService playerService,
      PlayerRoleService playerRoleService,
      TeamService teamService,
      AuthContext authContext,
      BallFeedService ballFeedService) {
    this.matchRepository = matchRepository;
    this.matchService = matchService;
    this.scoringService = scoringService;
    this.tournamentService = tournamentService;
    this.standingsService = standingsService;
    this.playerService = playerService;
    this.playerRoleService = playerRoleService;
    this.teamService = teamService;
    this.authContext = authContext;
    this.ballFeedService = ballFeedService;
  }

  @GetMapping("/live")
  public List<MatchSummaryResponse> live(
      @RequestParam(required = false) Long tournamentId,
      @RequestParam(defaultValue = "false") boolean mine) {
    Long userId = authContext.currentUserId();
    if (mine && userId == null) {
      return List.of();
    }
    return matchService.listSummaries("live", tournamentId, mine, userId);
  }

  @GetMapping("/matches")
  public List<MatchSummaryResponse> matches(
      @RequestParam(defaultValue = "all") String period,
      @RequestParam(required = false) Long tournamentId,
      @RequestParam(defaultValue = "false") boolean mine) {
    Long userId = authContext.currentUserId();
    if (mine && userId == null) {
      return List.of();
    }
    return matchService.listSummaries(period, tournamentId, mine, userId);
  }

  @GetMapping("/matches/{id}")
  public MatchDetailResponse match(@PathVariable Long id) {
    return matchService.getPublicDetail(id, authContext.currentUserId());
  }

  @GetMapping("/matches/{id}/scoreboard")
  public ScoreboardResponse scoreboard(@PathVariable Long id) {
    MatchEntity match = matchService.get(id);
    matchService.requirePublicMatch(match, authContext.currentUserId());
    return new ScoreboardResponse(scoringService.getScoreboard(id));
  }

  @GetMapping("/matches/{id}/ball-feed")
  public BallFeedResponse ballFeed(
      @PathVariable Long id,
      @RequestParam(defaultValue = "1") int innings,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "5") int size,
      @RequestParam(defaultValue = "false") boolean latest) {
    MatchEntity match = matchService.get(id);
    matchService.requirePublicMatch(match, authContext.currentUserId());
    return ballFeedService.getBallFeed(match, innings, page, size, latest);
  }

  @GetMapping("/tournaments")
  public List<TournamentResponse> tournaments() {
    return tournamentService.listAllPublic().stream()
        .map(tournamentService::toResponse)
        .toList();
  }

  @GetMapping("/tournaments/{slug}")
  public TournamentResponse tournament(@PathVariable String slug) {
    return tournamentService.toResponse(
        tournamentService.resolvePublicTournament(slug, authContext.currentUserId()));
  }

  @GetMapping("/tournaments/{slug}/match-summaries")
  public List<MatchSummaryResponse> tournamentMatchSummaries(@PathVariable String slug) {
    var t = tournamentService.resolvePublicTournament(slug, authContext.currentUserId());
    return matchRepository.findByTournamentIdOrderByMatchNumberAsc(t.getId()).stream()
        .map(matchService::toMatchSummary)
        .toList();
  }

  @GetMapping("/tournaments/{slug}/matches")
  public List<MatchResponse> tournamentMatches(@PathVariable String slug) {
    var t = tournamentService.resolvePublicTournament(slug, authContext.currentUserId());
    return matchRepository.findByTournamentIdOrderByMatchNumberAsc(t.getId()).stream()
        .map(matchService::toResponse)
        .toList();
  }

  @GetMapping("/tournaments/{slug}/standings")
  public List<StandingRow> standings(@PathVariable String slug) {
    return standingsService.getStandings(
        tournamentService.resolvePublicTournament(slug, authContext.currentUserId()).getId());
  }

  @GetMapping("/tournaments/{slug}/standings/groups")
  public List<GroupStandingsResponse> groupedStandings(@PathVariable String slug) {
    return standingsService.getGroupedStandings(
        tournamentService.resolvePublicTournament(slug, authContext.currentUserId()).getId());
  }

  @GetMapping("/tournaments/{slug}/leaderboard/batting")
  public List<LeaderboardRow> batting(@PathVariable String slug) {
    return standingsService.battingLeaderboard(
        tournamentService.resolvePublicTournament(slug, authContext.currentUserId()).getId());
  }

  @GetMapping("/tournaments/{slug}/leaderboard/bowling")
  public List<LeaderboardRow> bowling(@PathVariable String slug) {
    return standingsService.bowlingLeaderboard(
        tournamentService.resolvePublicTournament(slug, authContext.currentUserId()).getId());
  }

  @GetMapping("/players/{id}")
  public PlayerProfileResponse player(@PathVariable Long id) {
    return playerService.getProfile(id, null);
  }

  @GetMapping("/teams/{id}")
  public TeamPublicProfileResponse team(@PathVariable Long id) {
    return teamService.getPublicProfile(id);
  }

  @GetMapping("/players/{id}/recent-form")
  public List<PlayerRecentFormRow> playerRecentForm(@PathVariable Long id) {
    return playerService.recentFormForPlayer(id);
  }

  @GetMapping("/players/{id}/tournament-stats")
  public PageResponse<PlayerTournamentStatsRow> playerTournamentStats(
      @PathVariable Long id,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "5") int size) {
    return playerService.tournamentStatsPageForPlayer(id, page, size);
  }

  @GetMapping("/players/{id}/awards")
  public PageResponse<PlayerAwardRow> playerAwards(
      @PathVariable Long id,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "5") int size) {
    return playerService.awardsForPlayer(id, page, size);
  }

  @GetMapping("/player-roles")
  public PlayerRolesCatalogResponse playerRoles() {
    return playerRoleService.getCatalog();
  }

  @GetMapping("/search")
  public List<TournamentResponse> search(@RequestParam(defaultValue = "") String q) {
    if (q.isBlank()) {
      return List.of();
    }
    return tournamentService
        .listPublic(q.trim())
        .stream()
        .map(tournamentService::toResponse)
        .toList();
  }
}
