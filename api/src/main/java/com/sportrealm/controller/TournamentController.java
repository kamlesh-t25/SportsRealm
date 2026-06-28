package com.sportrealm.controller;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.dto.AddSquadPlayerRequest;
import com.sportrealm.dto.CreatePlayerRequest;
import com.sportrealm.dto.CreateTeamRequest;
import com.sportrealm.dto.CreateTournamentRequest;
import com.sportrealm.dto.LeaderboardRow;
import com.sportrealm.dto.MatchResponse;
import com.sportrealm.dto.PlayerResponse;
import com.sportrealm.dto.PlayerRecentFormRow;
import com.sportrealm.dto.PlayerTournamentStatsRow;
import com.sportrealm.dto.PublishChecklistResponse;
import com.sportrealm.dto.CreateMatchRequest;
import com.sportrealm.dto.FixturePlanDto;
import com.sportrealm.dto.FixturePreviewResponse;
import com.sportrealm.dto.GenerateFixturesRequest;
import com.sportrealm.dto.GroupSettingsRequest;
import com.sportrealm.dto.GroupStandingsResponse;
import com.sportrealm.dto.RegisteredTeamResponse;
import com.sportrealm.dto.UpdateMatchRequest;
import com.sportrealm.dto.UpdateTeamGroupRequest;
import com.sportrealm.dto.UpdateTournamentRequest;
import com.sportrealm.dto.UserLookupResponse;
import com.sportrealm.dto.BulkRegisterTeamsRequest;
import com.sportrealm.dto.RegisterTeamRequest;
import com.sportrealm.dto.ScorerCandidateResponse;
import com.sportrealm.dto.StandingRow;
import com.sportrealm.dto.TeamResponse;
import com.sportrealm.dto.UpdatePlayerRequest;
import com.sportrealm.dto.TournamentResponse;
import com.sportrealm.service.AuthContext;
import com.sportrealm.service.BracketService;
import com.sportrealm.service.FixtureService;
import com.sportrealm.service.MatchService;
import com.sportrealm.service.OrganizationService;
import com.sportrealm.service.PlayerService;
import com.sportrealm.service.StandingsService;
import com.sportrealm.service.TeamService;
import com.sportrealm.service.TournamentService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class TournamentController {

  private final TournamentService tournamentService;
  private final TeamService teamService;
  private final PlayerService playerService;
  private final FixtureService fixtureService;
  private final BracketService bracketService;
  private final MatchService matchService;
  private final StandingsService standingsService;
  private final OrganizationService organizationService;
  private final AuthContext authContext;

  public TournamentController(
      TournamentService tournamentService,
      TeamService teamService,
      PlayerService playerService,
      FixtureService fixtureService,
      BracketService bracketService,
      MatchService matchService,
      StandingsService standingsService,
      OrganizationService organizationService,
      AuthContext authContext) {
    this.tournamentService = tournamentService;
    this.teamService = teamService;
    this.playerService = playerService;
    this.fixtureService = fixtureService;
    this.bracketService = bracketService;
    this.matchService = matchService;
    this.standingsService = standingsService;
    this.organizationService = organizationService;
    this.authContext = authContext;
  }

  @PostMapping("/organizations/{orgId}/tournaments")
  public TournamentResponse createTournament(
      @PathVariable Long orgId, @Valid @RequestBody CreateTournamentRequest request) {
    return tournamentService.create(orgId, authContext.currentUserId(), request);
  }

  @GetMapping("/organizations/{orgId}/tournaments")
  public List<TournamentResponse> listTournaments(@PathVariable Long orgId) {
    return tournamentService.listByOrg(orgId, authContext.currentUserId());
  }

  @GetMapping("/tournaments/{id}")
  public TournamentResponse getTournament(@PathVariable Long id) {
    return tournamentService.getResponse(id, authContext.currentUserId());
  }

  @PatchMapping("/tournaments/{id}")
  public TournamentResponse updateTournament(
      @PathVariable Long id, @RequestBody UpdateTournamentRequest request) {
    return tournamentService.update(id, authContext.currentUserId(), request);
  }

  @PostMapping("/tournaments/{id}/publish")
  public TournamentResponse publish(@PathVariable Long id) {
    return tournamentService.publish(id, authContext.currentUserId());
  }

  @GetMapping("/tournaments/{id}/publish-checklist")
  public PublishChecklistResponse publishChecklist(@PathVariable Long id) {
    return tournamentService.publishChecklist(id, authContext.currentUserId());
  }

  @GetMapping("/organizations/{orgId}/users/lookup")
  public UserLookupResponse lookupUser(
      @PathVariable Long orgId, @RequestParam String email) {
    return playerService.lookupUserForOrg(orgId, authContext.currentUserId(), email);
  }

  @PostMapping("/organizations/{orgId}/players/from-email")
  public PlayerResponse createPlayerFromEmail(
      @PathVariable Long orgId, @RequestParam String email) {
    return playerService.ensureOrgPlayerFromEmail(orgId, authContext.currentUserId(), email);
  }

  @PostMapping("/organizations/{orgId}/teams")
  public TeamResponse createTeamLegacy(
      @PathVariable Long orgId, @Valid @RequestBody CreateTeamRequest request) {
    organizationService.requireAdmin(orgId, authContext.currentUserId());
    return teamService.create(authContext.currentUserId(), orgId, request);
  }

  @GetMapping("/organizations/{orgId}/teams")
  public List<TeamResponse> listTeamsLegacy(@PathVariable Long orgId) {
    organizationService.requireMember(orgId, authContext.currentUserId());
    return teamService.listByOrg(orgId, authContext.currentUserId());
  }

  @GetMapping("/tournaments/{id}/teams")
  public List<RegisteredTeamResponse> listTournamentTeams(@PathVariable Long id) {
    var t = tournamentService.get(id);
    organizationService.requireMember(t.getOrgId(), authContext.currentUserId());
    return teamService.listRegisteredTeams(id);
  }

  @PatchMapping("/tournaments/{id}/teams/{teamId}/group")
  public RegisteredTeamResponse assignTeamGroup(
      @PathVariable Long id,
      @PathVariable Long teamId,
      @Valid @RequestBody UpdateTeamGroupRequest request) {
    var t = tournamentService.get(id);
    organizationService.requireAdmin(t.getOrgId(), authContext.requireUserId());
    return teamService.assignGroup(id, teamId, request.groupName(), authContext.requireUserId());
  }

  @PatchMapping("/tournaments/{id}/groups/settings")
  public List<RegisteredTeamResponse> updateGroupSettings(
      @PathVariable Long id, @RequestBody GroupSettingsRequest request) {
    return fixtureService.updateGroupSettings(id, authContext.requireUserId(), request);
  }

  @PostMapping("/tournaments/{id}/teams/rebalance-groups")
  public List<RegisteredTeamResponse> rebalanceGroups(
      @PathVariable Long id, @RequestParam(defaultValue = "false") boolean force) {
    var t = tournamentService.get(id);
    organizationService.requireAdmin(t.getOrgId(), authContext.requireUserId());
    if (force) {
      teamService.rebalanceGroups(id);
    } else {
      teamService.rebalanceGroupsIfNeeded(id);
    }
    return teamService.listRegisteredTeams(id);
  }

  @PostMapping("/tournaments/{id}/teams")
  public void registerTeam(@PathVariable Long id, @Valid @RequestBody RegisterTeamRequest request) {
    var t = tournamentService.get(id);
    organizationService.requireAdmin(t.getOrgId(), authContext.currentUserId());
    teamService.registerInTournament(id, request);
  }

  @PostMapping("/tournaments/{id}/teams/bulk")
  public List<RegisteredTeamResponse> registerTeamsBulk(
      @PathVariable Long id, @Valid @RequestBody BulkRegisterTeamsRequest request) {
    var t = tournamentService.get(id);
    organizationService.requireAdmin(t.getOrgId(), authContext.currentUserId());
    return teamService.registerInTournamentBulk(id, request.teamIds());
  }

  @DeleteMapping("/tournaments/{id}/teams/{teamId}")
  public void unregisterTeam(@PathVariable Long id, @PathVariable Long teamId) {
    var t = tournamentService.get(id);
    organizationService.requireAdmin(t.getOrgId(), authContext.currentUserId());
    teamService.unregisterFromTournament(id, teamId);
  }

  @PostMapping("/organizations/{orgId}/players")
  public PlayerResponse createPlayer(
      @PathVariable Long orgId, @Valid @RequestBody CreatePlayerRequest request) {
    return playerService.create(orgId, authContext.currentUserId(), request);
  }

  @GetMapping("/organizations/{orgId}/players")
  public List<PlayerResponse> listPlayers(
      @PathVariable Long orgId,
      @org.springframework.web.bind.annotation.RequestParam(required = false) String sortBy,
      @org.springframework.web.bind.annotation.RequestParam(required = false) String role) {
    return playerService.listByOrg(orgId, authContext.currentUserId(), sortBy, role);
  }

  @PatchMapping("/organizations/{orgId}/players/{playerId}")
  public PlayerResponse updatePlayer(
      @PathVariable Long orgId,
      @PathVariable Long playerId,
      @Valid @RequestBody UpdatePlayerRequest request) {
    return playerService.update(orgId, playerId, authContext.currentUserId(), request);
  }

  @PostMapping("/tournaments/{id}/squads")
  public void addSquad(
      @PathVariable Long id, @Valid @RequestBody AddSquadPlayerRequest request) {
    var t = tournamentService.get(id);
    organizationService.requireAdmin(t.getOrgId(), authContext.currentUserId());
    playerService.addToSquad(id, authContext.currentUserId(), request);
  }

  @GetMapping("/tournaments/{id}/squads")
  public List<PlayerResponse> squad(
      @PathVariable Long id, @org.springframework.web.bind.annotation.RequestParam Long teamId) {
    return playerService.squad(id, teamId, authContext.currentUserId());
  }

  @GetMapping("/tournaments/{id}/fixture-plan")
  public FixturePlanDto getFixturePlan(@PathVariable Long id) {
    return fixtureService.getPlan(id, authContext.requireUserId());
  }

  @PutMapping("/tournaments/{id}/fixture-plan")
  public FixturePlanDto saveFixturePlan(
      @PathVariable Long id,
      @RequestBody FixturePlanDto plan,
      @RequestParam(defaultValue = "false") boolean rebalanceGroups) {
    return fixtureService.savePlan(id, authContext.requireUserId(), plan, rebalanceGroups);
  }

  @GetMapping("/tournaments/{id}/fixtures/preview")
  public FixturePreviewResponse previewFixtures(@PathVariable Long id) {
    return fixtureService.preview(id, authContext.currentUserId());
  }

  @PostMapping("/tournaments/{id}/fixtures/generate")
  public List<MatchResponse> generateFixtures(
      @PathVariable Long id, @RequestBody(required = false) GenerateFixturesRequest request) {
    List<MatchEntity> matches =
        fixtureService.generateFixtures(id, authContext.currentUserId(), request);
    return matches.stream().map(matchService::toResponse).toList();
  }

  @PostMapping("/tournaments/{id}/matches")
  public MatchResponse createMatch(
      @PathVariable Long id, @Valid @RequestBody CreateMatchRequest request) {
    return matchService.toResponse(
        fixtureService.createMatch(id, authContext.currentUserId(), request));
  }

  @PatchMapping("/tournaments/{id}/matches/{matchId}")
  public MatchResponse updateMatch(
      @PathVariable Long id,
      @PathVariable Long matchId,
      @Valid @RequestBody UpdateMatchRequest request) {
    return matchService.toResponse(
        fixtureService.updateMatch(id, matchId, authContext.currentUserId(), request));
  }

  @DeleteMapping("/tournaments/{id}/matches/{matchId}")
  public void deleteMatch(@PathVariable Long id, @PathVariable Long matchId) {
    fixtureService.deleteMatch(id, matchId, authContext.currentUserId());
  }

  @PostMapping("/tournaments/{id}/fixtures/playoffs")
  public List<MatchResponse> generatePlayoffs(@PathVariable Long id) {
    return bracketService.generatePlayoffsFromGroups(id, authContext.currentUserId()).stream()
        .map(matchService::toResponse)
        .toList();
  }

  @GetMapping("/tournaments/{id}/matches")
  public List<MatchResponse> listMatches(@PathVariable Long id) {
    return matchService.listByTournament(id, authContext.currentUserId());
  }

  @GetMapping("/tournaments/{id}/scorer-search")
  public List<ScorerCandidateResponse> searchScorerCandidates(
      @PathVariable Long id, @RequestParam String q) {
    return matchService.searchScorerCandidates(id, authContext.currentUserId(), q);
  }

  @GetMapping("/tournaments/{id}/standings")
  public List<StandingRow> standings(
      @PathVariable Long id, @RequestParam(required = false) String group) {
    tournamentService.getResponse(id, authContext.currentUserId());
    return standingsService.getStandings(id, group);
  }

  @GetMapping("/tournaments/{id}/standings/groups")
  public List<GroupStandingsResponse> groupedStandings(@PathVariable Long id) {
    tournamentService.getResponse(id, authContext.currentUserId());
    return standingsService.getGroupedStandings(id);
  }

  @GetMapping("/tournaments/{id}/leaderboard/batting")
  public List<LeaderboardRow> batting(@PathVariable Long id) {
    tournamentService.getResponse(id, authContext.currentUserId());
    return standingsService.battingLeaderboard(id);
  }

  @GetMapping("/tournaments/{id}/leaderboard/bowling")
  public List<LeaderboardRow> bowling(@PathVariable Long id) {
    tournamentService.getResponse(id, authContext.currentUserId());
    return standingsService.bowlingLeaderboard(id);
  }

  @GetMapping("/tournaments/{id}/leaderboard/catches")
  public List<LeaderboardRow> catches(@PathVariable Long id) {
    tournamentService.getResponse(id, authContext.currentUserId());
    return standingsService.catchesLeaderboard(id);
  }

  @GetMapping("/tournaments/{id}/leaderboard/mvp")
  public List<LeaderboardRow> mvp(@PathVariable Long id) {
    tournamentService.getResponse(id, authContext.currentUserId());
    return standingsService.mvpLeaderboard(id);
  }
}
