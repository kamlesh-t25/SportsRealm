package com.sportrealm.service;

import com.sportrealm.domain.BallType;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.PlayerCareerStatsByBallTypeEntity;
import com.sportrealm.domain.PlayerCareerStatsEntity;
import com.sportrealm.domain.PlayerEntity;
import com.sportrealm.domain.PlayerRecentPerformanceEntity;
import com.sportrealm.domain.PlayerTournamentStatsEntity;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.domain.TeamMemberStatus;
import com.sportrealm.domain.TournamentSquadEntity;
import com.sportrealm.domain.UserEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.dto.AddSquadPlayerRequest;
import com.sportrealm.dto.CreatePlayerRequest;
import com.sportrealm.dto.PageResponse;
import com.sportrealm.dto.PlayerAwardRow;
import com.sportrealm.dto.PlayerCareerStatsDto;
import com.sportrealm.dto.PlayerProfileResponse;
import com.sportrealm.dto.PlayerRecentFormRow;
import com.sportrealm.dto.PlayerResponse;
import com.sportrealm.dto.PlayerTournamentStatsRow;
import com.sportrealm.dto.UpdatePlayerProfileRequest;
import com.sportrealm.dto.UpdatePlayerRequest;
import com.sportrealm.dto.UserLookupResponse;
import com.sportrealm.repository.MatchOfficialRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.PlayerCareerStatsByBallTypeRepository;
import com.sportrealm.repository.PlayerCareerStatsRepository;
import com.sportrealm.repository.PlayerRecentPerformanceRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.PlayerTournamentStatsRepository;
import com.sportrealm.repository.TeamMemberRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.TournamentSquadRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import com.sportrealm.repository.UserRepository;
import com.sportrealm.domain.TeamMemberRole;
import com.sportrealm.domain.TeamMemberStatus;
import com.sportrealm.sport.cricket.CricketMatchState;
import com.sportrealm.util.CricketDismissalUtils;
import com.sportrealm.util.PlayerFieldingStats;
import com.sportrealm.util.PlayerTeamResolver;
import com.sportrealm.domain.MatchEntity;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PlayerService {

  private final PlayerRepository playerRepository;
  private final PlayerCareerStatsRepository careerStatsRepository;
  private final PlayerCareerStatsByBallTypeRepository careerStatsByBallTypeRepository;
  private final TournamentSquadRepository squadRepository;
  private final OrganizationService organizationService;
  private final UserRepository userRepository;
  private final PlayerRoleService playerRoleService;
  private final PlayerRecentPerformanceRepository recentPerformanceRepository;
  private final PlayerTournamentStatsRepository tournamentStatsRepository;
  private final TournamentRepository tournamentRepository;
  private final TournamentTeamRepository tournamentTeamRepository;
  private final MatchRepository matchRepository;
  private final TeamRepository teamRepository;
  private final TeamMemberRepository teamMemberRepository;
  private final MatchOfficialRepository matchOfficialRepository;
  private final PlayerAwardsCacheService awardsCache;
  private final MatchRulesService matchRulesService;
  private final PlayingXiService playingXiService;
  private final ScoringService scoringService;

  public PlayerService(
      PlayerRepository playerRepository,
      PlayerCareerStatsRepository careerStatsRepository,
      PlayerCareerStatsByBallTypeRepository careerStatsByBallTypeRepository,
      TournamentSquadRepository squadRepository,
      OrganizationService organizationService,
      UserRepository userRepository,
      PlayerRoleService playerRoleService,
      PlayerRecentPerformanceRepository recentPerformanceRepository,
      PlayerTournamentStatsRepository tournamentStatsRepository,
      TournamentRepository tournamentRepository,
      TournamentTeamRepository tournamentTeamRepository,
      MatchRepository matchRepository,
      TeamRepository teamRepository,
      TeamMemberRepository teamMemberRepository,
      MatchOfficialRepository matchOfficialRepository,
      PlayerAwardsCacheService awardsCache,
      MatchRulesService matchRulesService,
      @Lazy PlayingXiService playingXiService,
      @Lazy ScoringService scoringService) {
    this.playerRepository = playerRepository;
    this.careerStatsRepository = careerStatsRepository;
    this.careerStatsByBallTypeRepository = careerStatsByBallTypeRepository;
    this.squadRepository = squadRepository;
    this.organizationService = organizationService;
    this.userRepository = userRepository;
    this.playerRoleService = playerRoleService;
    this.recentPerformanceRepository = recentPerformanceRepository;
    this.tournamentStatsRepository = tournamentStatsRepository;
    this.tournamentRepository = tournamentRepository;
    this.tournamentTeamRepository = tournamentTeamRepository;
    this.matchRepository = matchRepository;
    this.teamRepository = teamRepository;
    this.teamMemberRepository = teamMemberRepository;
    this.matchOfficialRepository = matchOfficialRepository;
    this.awardsCache = awardsCache;
    this.matchRulesService = matchRulesService;
    this.playingXiService = playingXiService;
    this.scoringService = scoringService;
  }

  @EventListener(ApplicationReadyEvent.class)
  @Transactional
  public void recomputeCareerStatsOnStartup() {
    List<Long> playerIds =
        careerStatsRepository.findAll().stream()
            .filter(cs -> cs.getMatchesPlayed() > 0)
            .map(PlayerCareerStatsEntity::getPlayerId)
            .distinct()
            .toList();
    if (playerIds.isEmpty()) {
      return;
    }
    recomputeCareerStatsForPlayers(
        playerIds,
        m ->
            scoringService.loadOrInitState(
                m, tournamentRepository.findById(m.getTournamentId()).orElseThrow()));
  }

  @Transactional
  public PlayerResponse create(Long orgId, Long userId, CreatePlayerRequest request) {
    organizationService.requireAdmin(orgId, userId);
    PlayerEntity player = new PlayerEntity();
    player.setOrgId(orgId);
    player.setName(request.name().trim());
    applyRoles(
        player, request.primaryRole(), request.battingHand(), request.bowlingStyle());
    linkUserIfPresent(player, request.linkUserEmail());
    playerRepository.save(player);
    ensureCareerStats(player.getId());
    return toResponse(player);
  }

  @Transactional
  public PlayerResponse update(Long orgId, Long playerId, Long userId, UpdatePlayerRequest request) {
    organizationService.requireAdmin(orgId, userId);
    PlayerEntity player = requireOrgPlayer(orgId, playerId);
    linkUserIfPresent(player, request.linkUserEmail());
    applyRoles(
        player, request.primaryRole(), request.battingHand(), request.bowlingStyle());
    return toResponse(player);
  }

  @Transactional
  public PlayerProfileResponse updateProfile(
      Long playerId, Long userId, UpdatePlayerProfileRequest request) {
    PlayerEntity player = get(playerId);
    if (!canEditProfile(player, userId)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to edit this profile");
    }
    applyRoles(
        player, request.primaryRole(), request.battingHand(), request.bowlingStyle());
    return toProfileResponse(player, userId, aggregateStatsForUser(userId));
  }

  public List<PlayerResponse> listByOrg(Long orgId, Long userId, String sortBy, String roleFilter) {
    organizationService.requireMember(orgId, userId);
    String filter =
        roleFilter != null && !roleFilter.isBlank()
            ? playerRoleService.normalize(PlayerRoleService.PRIMARY_ROLE, roleFilter)
            : null;
    List<PlayerEntity> players;
    if (filter != null) {
      players = playerRepository.findByOrgIdAndPrimaryRoleOrderByNameAsc(orgId, filter);
    } else if ("role".equalsIgnoreCase(sortBy)) {
      players = playerRepository.findByOrgIdOrderByPrimaryRoleAscNameAsc(orgId);
    } else {
      players = playerRepository.findByOrgIdOrderByNameAsc(orgId);
    }
    return players.stream().map(this::toResponse).toList();
  }

  public PlayerProfileResponse getProfile(Long playerId, Long viewerUserId) {
    PlayerEntity player = get(playerId);
    PlayerCareerStatsDto stats =
        player.getUserId() != null
            ? aggregateStatsForUser(player.getUserId())
            : toStatsDto(ensureCareerStats(player.getId()));
    return toProfileResponse(player, viewerUserId, stats);
  }

  @Transactional
  public PlayerProfileResponse getMyLinkedProfile(Long userId) {
    UserEntity user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    PlayerEntity personal = ensurePersonalPlayer(user);
    return toProfileResponse(personal, userId, aggregateStatsForUser(userId));
  }

  @Transactional
  public PlayerEntity ensurePersonalPlayer(UserEntity user) {
    return playerRepository
        .findByUserIdAndOrgIdIsNull(user.getId())
        .map(
            existing -> {
              syncPersonalName(existing, user);
              return existing;
            })
        .orElseGet(
            () -> {
              PlayerEntity player = new PlayerEntity();
              player.setUserId(user.getId());
              player.setOrgId(null);
              player.setName(displayNameOrEmail(user));
              playerRepository.save(player);
              ensureCareerStats(player.getId());
              return player;
            });
  }

  @EventListener(ApplicationReadyEvent.class)
  @Transactional
  public void backfillPersonalPlayers() {
    for (UserEntity user : userRepository.findAll()) {
      ensurePersonalPlayer(user);
    }
  }

  private static void syncPersonalName(PlayerEntity player, UserEntity user) {
    String name = displayNameOrEmail(user);
    if (name != null && !name.equals(player.getName())) {
      player.setName(name);
    }
  }

  private static String displayNameOrEmail(UserEntity user) {
    if (user.getDisplayName() != null && !user.getDisplayName().isBlank()) {
      return user.getDisplayName().trim();
    }
    return user.getEmail();
  }

  private PlayerCareerStatsDto aggregateStatsForUser(Long userId) {
    PlayerCareerStatsEntity merged = new PlayerCareerStatsEntity();
    merged.setPlayerId(-1L);
    for (PlayerEntity player : playerRepository.findAllByUserId(userId)) {
      PlayerCareerStatsEntity cs = ensureCareerStats(player.getId());
      merged.setMatchesPlayed(merged.getMatchesPlayed() + cs.getMatchesPlayed());
      merged.setMatchesWon(merged.getMatchesWon() + cs.getMatchesWon());
      merged.setMatchesLost(merged.getMatchesLost() + cs.getMatchesLost());
      merged.setMatchesTied(merged.getMatchesTied() + cs.getMatchesTied());
      merged.setRuns(merged.getRuns() + cs.getRuns());
      merged.setBallsFaced(merged.getBallsFaced() + cs.getBallsFaced());
      merged.setFours(merged.getFours() + cs.getFours());
      merged.setSixes(merged.getSixes() + cs.getSixes());
      merged.setDismissals(merged.getDismissals() + cs.getDismissals());
      merged.setHighestScore(Math.max(merged.getHighestScore(), cs.getHighestScore()));
      merged.setWickets(merged.getWickets() + cs.getWickets());
      merged.setBallsBowled(merged.getBallsBowled() + cs.getBallsBowled());
      merged.setRunsConceded(merged.getRunsConceded() + cs.getRunsConceded());
      merged.setAwards(merged.getAwards() + cs.getAwards());
      merged.setCatches(merged.getCatches() + cs.getCatches());
      merged.setStumpings(merged.getStumpings() + cs.getStumpings());
      merged.setRunOuts(merged.getRunOuts() + cs.getRunOuts());
      merged.setMatchesAsCaptain(merged.getMatchesAsCaptain() + cs.getMatchesAsCaptain());
      merged.setTossesWonAsCaptain(merged.getTossesWonAsCaptain() + cs.getTossesWonAsCaptain());
      merged.setMatchesWonAsCaptain(merged.getMatchesWonAsCaptain() + cs.getMatchesWonAsCaptain());
      if (cs.getBestBowlingWickets() > merged.getBestBowlingWickets()
          || (cs.getBestBowlingWickets() == merged.getBestBowlingWickets()
              && cs.getBestBowlingWickets() > 0
              && cs.getBestBowlingRuns() < merged.getBestBowlingRuns())) {
        merged.setBestBowlingWickets(cs.getBestBowlingWickets());
        merged.setBestBowlingRuns(cs.getBestBowlingRuns());
      }
    }
    return toStatsDto(merged);
  }

  @Transactional
  public PlayerProfileResponse claimProfile(Long playerId, Long userId) {
    PlayerEntity personal =
        playerRepository
            .findByUserIdAndOrgIdIsNull(userId)
            .orElseGet(
                () ->
                    ensurePersonalPlayer(
                        userRepository
                            .findById(userId)
                            .orElseThrow(
                                () ->
                                    new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "User not found"))));
    if (personal.getId().equals(playerId)) {
      return toProfileResponse(personal, userId, aggregateStatsForUser(userId));
    }
    PlayerEntity player = get(playerId);
    if (player.getOrgId() == null) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Cannot claim another personal player profile");
    }
    if (player.getUserId() != null && !player.getUserId().equals(userId)) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "This roster player is already linked to another account");
    }
    player.setUserId(userId);
    playerRepository.save(player);
    return toProfileResponse(player, userId, aggregateStatsForUser(userId));
  }

  @Transactional
  public void awardManOfTheMatch(Long playerId) {
    PlayerCareerStatsEntity cs = ensureCareerStats(playerId);
    cs.setAwards(cs.getAwards() + 1);
    careerStatsRepository.save(cs);
    invalidateAwardsCacheForPlayer(playerId);
  }

  @Transactional
  public void addToSquad(Long tournamentId, Long userId, AddSquadPlayerRequest request) {
    TournamentEntity tournament =
        tournamentRepository
            .findById(tournamentId)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
    organizationService.requireAdmin(tournament.getOrgId(), userId);
    if (!tournamentTeamRepository.existsByTournamentIdAndTeamId(tournamentId, request.teamId())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Team is not registered in this tournament");
    }
    requireOrgPlayer(tournament.getOrgId(), request.playerId());
    if (squadRepository.existsByTournamentIdAndTeamIdAndPlayerId(
        tournamentId, request.teamId(), request.playerId())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Player is already in this squad");
    }
    squadRepository
        .findByTournamentIdAndPlayerId(tournamentId, request.playerId())
        .ifPresent(
            existing -> {
              if (!existing.getTeamId().equals(request.teamId())) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Player is already in another team squad");
              }
            });
    TournamentSquadEntity squad = new TournamentSquadEntity();
    squad.setTournamentId(tournamentId);
    squad.setTeamId(request.teamId());
    squad.setPlayerId(request.playerId());
    squadRepository.save(squad);
  }

  /** Active team members as scoring lineup (personal player profile per user). */
  public List<PlayerResponse> lineupFromTeamMembers(Long teamId) {
    teamRepository
        .findById(teamId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));
    return teamMemberRepository
        .findByTeamIdAndStatusOrderByCreatedAtAsc(teamId, TeamMemberStatus.ACTIVE)
        .stream()
        .map(
            member ->
                toResponse(
                    ensurePersonalPlayer(
                        userRepository.findById(member.getUserId()).orElseThrow())))
        .toList();
  }

  public List<String> lineupNamesForTeam(Long teamId) {
    return lineupFromTeamMembers(teamId).stream().map(PlayerResponse::name).toList();
  }

  public List<PlayerResponse> squad(Long tournamentId, Long teamId, Long userId) {
    TournamentEntity tournament =
        tournamentRepository
            .findById(tournamentId)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
    requireSquadReadAccess(tournament, userId);
    if (!tournamentTeamRepository.existsByTournamentIdAndTeamId(tournamentId, teamId)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Team is not in this tournament");
    }
    return lineupFromTeamMembers(teamId);
  }

  private void requireSquadReadAccess(TournamentEntity tournament, Long userId) {
    if (userId == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
    }
    if (tournament.getStatus() != TournamentStatus.DRAFT) {
      return;
    }
    if (organizationService.isMember(tournament.getOrgId(), userId)) {
      return;
    }
    boolean isMatchOfficial =
        matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournament.getId()).stream()
            .anyMatch(m -> matchOfficialRepository.existsByMatchIdAndUserId(m.getId(), userId));
    if (isMatchOfficial) {
      return;
    }
    throw new ResponseStatusException(
        HttpStatus.FORBIDDEN, "Lineup is not public until the tournament is published");
  }

  public PlayerEntity get(Long playerId) {
    return playerRepository
        .findById(playerId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Player not found"));
  }

  @Transactional
  public void updateCareerStatsAfterMatch(MatchEntity match, CricketMatchState state) {
    applyCareerStatsFromMatch(match, state, true);
  }

  /** Rebuilds career totals (including highest score and best bowling) from all confirmed matches. */
  @Transactional
  public void recomputeCareerStatsForPlayers(
      Collection<Long> playerIds, Function<MatchEntity, CricketMatchState> stateLoader) {
    if (playerIds == null || playerIds.isEmpty()) {
      return;
    }
    Set<Long> ids = new HashSet<>(playerIds);
    for (Long playerId : ids) {
      resetCareerStats(playerId);
      careerStatsByBallTypeRepository.deleteByPlayerId(playerId);
      recentPerformanceRepository.deleteByPlayerId(playerId);
    }

    List<MatchEntity> finalized =
        matchRepository.findByFinalizedAtIsNotNullOrderByScheduledAtAscMatchNumberAsc();
    for (MatchEntity match : finalized) {
      CricketMatchState state = stateLoader.apply(match);
      boolean involved =
          state.getPlayerStats().keySet().stream().anyMatch(ids::contains)
              || PlayerTeamResolver.playingXiPlayerIds(match, playingXiService).stream()
                  .anyMatch(ids::contains)
              || (match.getMotmPlayerId() != null && ids.contains(match.getMotmPlayerId()));
      if (!involved) {
        continue;
      }
      applyCareerStatsFromMatch(match, state, true);
    }

    for (MatchEntity match : finalized) {
      if (match.getMotmPlayerId() != null && ids.contains(match.getMotmPlayerId())) {
        PlayerCareerStatsEntity cs = ensureCareerStats(match.getMotmPlayerId());
        cs.setAwards(cs.getAwards() + 1);
        careerStatsRepository.save(cs);
      }
    }
  }

  private void applyCareerStatsFromMatch(
      MatchEntity match, CricketMatchState state, boolean recordRecent) {
    TournamentEntity tournament =
        tournamentRepository
            .findById(match.getTournamentId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
    BallType ballType = matchRulesService.effectiveBallType(match, tournament);
    TeamEntity home =
        teamRepository
            .findById(match.getHomeTeamId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Home team not found"));
    TeamEntity away =
        teamRepository
            .findById(match.getAwayTeamId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Away team not found"));

    Map<Long, Long> playerTeam =
        PlayerTeamResolver.playerTeamMap(match, home, away, playingXiService, this);
    Set<Long> playingXi = PlayerTeamResolver.playingXiPlayerIds(match, playingXiService);
    Map<Long, PlayerFieldingStats.Credits> fielding = PlayerFieldingStats.fromMatchState(state);

    Long winner =
        match.getWinnerTeamId() != null ? match.getWinnerTeamId() : state.getWinnerTeamId();
    boolean isTie =
        "TIE".equals(match.getResultType()) || "TIE".equals(state.getResultType());
    Long tossWinner =
        match.getTossWinnerTeamId() != null
            ? match.getTossWinnerTeamId()
            : state.getTossWinnerTeamId();

    Set<Long> matchParticipants =
        playingXi.isEmpty()
            ? state.getPlayerStats().keySet().stream()
                .filter(playerTeam::containsKey)
                .collect(Collectors.toCollection(HashSet::new))
            : playingXi;

    for (Long playerId : matchParticipants) {
      Long teamId = playerTeam.get(playerId);
      if (teamId == null) {
        continue;
      }
      PlayerCareerStatsEntity cs = ensureCareerStats(playerId);
      PlayerCareerStatsByBallTypeEntity ballCs =
          ensureCareerStatsByBallType(playerId, ballType);
      cs.setMatchesPlayed(cs.getMatchesPlayed() + 1);
      ballCs.setMatchesPlayed(ballCs.getMatchesPlayed() + 1);

      if (winner != null || isTie) {
        if (isTie) {
          cs.setMatchesTied(cs.getMatchesTied() + 1);
          ballCs.setMatchesTied(ballCs.getMatchesTied() + 1);
        } else if (winner.equals(teamId)) {
          cs.setMatchesWon(cs.getMatchesWon() + 1);
          ballCs.setMatchesWon(ballCs.getMatchesWon() + 1);
        } else if (teamId.equals(match.getHomeTeamId()) || teamId.equals(match.getAwayTeamId())) {
          cs.setMatchesLost(cs.getMatchesLost() + 1);
          ballCs.setMatchesLost(ballCs.getMatchesLost() + 1);
        }
      }

      if (isTeamCaptain(teamId, playerId)) {
        cs.setMatchesAsCaptain(cs.getMatchesAsCaptain() + 1);
        ballCs.setMatchesAsCaptain(ballCs.getMatchesAsCaptain() + 1);
        if (tossWinner != null && tossWinner.equals(teamId)) {
          cs.setTossesWonAsCaptain(cs.getTossesWonAsCaptain() + 1);
          ballCs.setTossesWonAsCaptain(ballCs.getTossesWonAsCaptain() + 1);
        }
        if (winner != null && winner.equals(teamId)) {
          cs.setMatchesWonAsCaptain(cs.getMatchesWonAsCaptain() + 1);
          ballCs.setMatchesWonAsCaptain(ballCs.getMatchesWonAsCaptain() + 1);
        }
      }
      careerStatsRepository.save(cs);
      careerStatsByBallTypeRepository.save(ballCs);
    }

    for (Map.Entry<Long, CricketMatchState.PlayerInningsStats> entry :
        state.getPlayerStats().entrySet()) {
      Long playerId = entry.getKey();
      CricketMatchState.PlayerInningsStats ps = entry.getValue();
      PlayerFieldingStats.Credits fc =
          fielding.getOrDefault(playerId, PlayerFieldingStats.Credits.ZERO);
      if (ps.getBalls() == 0 && ps.getBallsBowled() == 0 && fc.equals(PlayerFieldingStats.Credits.ZERO)) {
        continue;
      }

      PlayerCareerStatsEntity cs = ensureCareerStats(playerId);
      PlayerCareerStatsByBallTypeEntity ballCs =
          ensureCareerStatsByBallType(playerId, ballType);

      cs.setRuns(cs.getRuns() + ps.getRuns());
      ballCs.setRuns(ballCs.getRuns() + ps.getRuns());
      cs.setBallsFaced(cs.getBallsFaced() + ps.getBalls());
      ballCs.setBallsFaced(ballCs.getBallsFaced() + ps.getBalls());
      cs.setFours(cs.getFours() + ps.getFours());
      ballCs.setFours(ballCs.getFours() + ps.getFours());
      cs.setSixes(cs.getSixes() + ps.getSixes());
      ballCs.setSixes(ballCs.getSixes() + ps.getSixes());
      if (ps.isOut() && !ps.isRetiredHurt()) {
        cs.setDismissals(cs.getDismissals() + 1);
        ballCs.setDismissals(ballCs.getDismissals() + 1);
      }
      if (ps.getRuns() > cs.getHighestScore()) {
        cs.setHighestScore(ps.getRuns());
      }
      if (ps.getRuns() > ballCs.getHighestScore()) {
        ballCs.setHighestScore(ps.getRuns());
      }

      cs.setWickets(cs.getWickets() + ps.getWickets());
      ballCs.setWickets(ballCs.getWickets() + ps.getWickets());
      cs.setBallsBowled(cs.getBallsBowled() + ps.getBallsBowled());
      ballCs.setBallsBowled(ballCs.getBallsBowled() + ps.getBallsBowled());
      cs.setRunsConceded(cs.getRunsConceded() + ps.getRunsConceded());
      ballCs.setRunsConceded(ballCs.getRunsConceded() + ps.getRunsConceded());
      updateBestBowling(cs, ps.getWickets(), ps.getRunsConceded());
      updateBestBowlingByBallType(ballCs, ps.getWickets(), ps.getRunsConceded());

      cs.setCatches(cs.getCatches() + fc.catches());
      ballCs.setCatches(ballCs.getCatches() + fc.catches());
      cs.setStumpings(cs.getStumpings() + fc.stumpings());
      ballCs.setStumpings(ballCs.getStumpings() + fc.stumpings());
      cs.setRunOuts(cs.getRunOuts() + fc.runOuts());
      ballCs.setRunOuts(ballCs.getRunOuts() + fc.runOuts());

      careerStatsRepository.save(cs);
      careerStatsByBallTypeRepository.save(ballCs);
    }

    if (recordRecent) {
      recordRecentPerformances(
          match, state, tournament, playerTeam, matchParticipants, fielding);
    }
  }

  private boolean isTeamCaptain(Long teamId, Long playerId) {
    return playerRepository
        .findById(playerId)
        .flatMap(
            player -> {
              if (player.getUserId() == null) {
                return java.util.Optional.empty();
              }
              Long userId = player.getUserId();
              if (teamRepository
                  .findById(teamId)
                  .map(t -> userId.equals(t.getCreatedByUserId()))
                  .orElse(false)) {
                return java.util.Optional.of(true);
              }
              return teamMemberRepository
                  .findByTeamIdAndUserId(teamId, userId)
                  .filter(
                      m ->
                          m.getStatus() == TeamMemberStatus.ACTIVE
                              && m.getRole() == TeamMemberRole.CAPTAIN)
                  .map(m -> true);
            })
        .orElse(false);
  }

  private void resetCareerStats(Long playerId) {
    PlayerCareerStatsEntity cs = ensureCareerStats(playerId);
    cs.setMatchesPlayed(0);
    cs.setMatchesWon(0);
    cs.setMatchesLost(0);
    cs.setMatchesTied(0);
    cs.setRuns(0);
    cs.setBallsFaced(0);
    cs.setFours(0);
    cs.setSixes(0);
    cs.setDismissals(0);
    cs.setHighestScore(0);
    cs.setWickets(0);
    cs.setBallsBowled(0);
    cs.setRunsConceded(0);
    cs.setBestBowlingWickets(0);
    cs.setBestBowlingRuns(0);
    cs.setAwards(0);
    cs.setCatches(0);
    cs.setStumpings(0);
    cs.setRunOuts(0);
    cs.setMatchesAsCaptain(0);
    cs.setTossesWonAsCaptain(0);
    cs.setMatchesWonAsCaptain(0);
    careerStatsRepository.save(cs);
  }

  @Transactional
  public void revertManOfTheMatch(Long playerId) {
    PlayerCareerStatsEntity cs = ensureCareerStats(playerId);
    cs.setAwards(Math.max(0, cs.getAwards() - 1));
    careerStatsRepository.save(cs);
    invalidateAwardsCacheForPlayer(playerId);
  }

  public void invalidateAwardsCacheForPlayer(Long playerId) {
    playerRepository
        .findById(playerId)
        .map(PlayerEntity::getUserId)
        .ifPresent(awardsCache::invalidateUser);
  }

  public PageResponse<PlayerAwardRow> awardsForUser(Long userId, int page, int size) {
    int safeSize = Math.min(Math.max(size, 1), 20);
    int safePage = Math.max(page, 0);
    String cacheKey = "awards:user:" + userId + ":p" + safePage + ":s" + safeSize;
    var cached = awardsCache.get(cacheKey);
    if (cached.isPresent()) {
      return cached.get();
    }

    List<Long> playerIds =
        playerRepository.findAllByUserId(userId).stream().map(PlayerEntity::getId).toList();
    PageResponse<PlayerAwardRow> response = loadAwardsPage(playerIds, safePage, safeSize);
    awardsCache.put(cacheKey, response);
    return response;
  }

  public PageResponse<PlayerAwardRow> awardsForPlayer(Long playerId, int page, int size) {
    PlayerEntity player = get(playerId);
    if (player.getUserId() != null) {
      return awardsForUser(player.getUserId(), page, size);
    }
    int safeSize = Math.min(Math.max(size, 1), 20);
    int safePage = Math.max(page, 0);
    return loadAwardsPage(List.of(playerId), safePage, safeSize);
  }

  private PageResponse<PlayerAwardRow> loadAwardsPage(
      List<Long> playerIds, int page, int size) {
    if (playerIds.isEmpty()) {
      return new PageResponse<>(List.of(), page, size, 0, 0);
    }
    Page<MatchEntity> matches =
        matchRepository.findAwardsByMotmPlayerIds(playerIds, PageRequest.of(page, size));
    List<PlayerAwardRow> items = matches.getContent().stream().map(this::toAwardRow).toList();
    return new PageResponse<>(
        items, page, size, matches.getTotalElements(), matches.getTotalPages());
  }

  private PlayerAwardRow toAwardRow(MatchEntity match) {
    String tournamentName =
        tournamentRepository
            .findById(match.getTournamentId())
            .map(TournamentEntity::getName)
            .orElse("Tournament");
    String label = "Match #" + match.getMatchNumber();
    Instant awardedAt =
        match.getFinalizedAt() != null ? match.getFinalizedAt() : match.getScheduledAt();
    return new PlayerAwardRow(
        match.getId(), tournamentName, label, buildAwardResultText(match), awardedAt);
  }

  private String buildAwardResultText(MatchEntity match) {
    if ("TIE".equals(match.getResultType())) {
      return "Match tied";
    }
    Long winnerId = match.getWinnerTeamId();
    if (winnerId == null) {
      return "Player of the match";
    }
    String winnerName =
        teamRepository.findById(winnerId).map(TeamEntity::getName).orElse("Winner");
    Integer margin = match.getMargin();
    String marginUnit = match.getMarginUnit();
    if (margin == null || marginUnit == null) {
      return winnerName + " won";
    }
    if ("WICKETS".equalsIgnoreCase(marginUnit)) {
      return winnerName + " won by " + margin + " wicket" + (margin == 1 ? "" : "s");
    }
    return winnerName + " won by " + margin + " runs";
  }

  public UserLookupResponse lookupUserForOrg(Long orgId, Long adminUserId, String email) {
    organizationService.requireAdmin(orgId, adminUserId);
    if (email == null || email.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is required");
    }
    UserEntity user =
        userRepository
            .findByEmailIgnoreCase(email.trim())
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "No SportRealm account found for this email"));
    ensurePersonalPlayer(user);
    PlayerEntity orgPlayer = playerRepository.findByOrgIdAndUserId(orgId, user.getId()).orElse(null);
    return new UserLookupResponse(
        user.getId(),
        user.getEmail(),
        user.getDisplayName(),
        user.getAvatarUrl(),
        orgPlayer != null ? orgPlayer.getId() : null,
        orgPlayer != null ? orgPlayer.getName() : user.getDisplayName());
  }

  @Transactional
  public PlayerResponse ensureOrgPlayerFromEmail(Long orgId, Long adminUserId, String email) {
    UserLookupResponse lookup = lookupUserForOrg(orgId, adminUserId, email);
    if (lookup.playerId() != null) {
      return toResponse(get(lookup.playerId()));
    }
    UserEntity user =
        userRepository
            .findByEmailIgnoreCase(email.trim())
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    PlayerEntity player = new PlayerEntity();
    player.setOrgId(orgId);
    player.setUserId(user.getId());
    player.setName(displayNameOrEmail(user));
    playerRepository.save(player);
    ensureCareerStats(player.getId());
    return toResponse(player);
  }

  public List<PlayerRecentFormRow> recentFormForPlayer(Long playerId) {
    get(playerId);
    return mapRecentFormRows(
        recentPerformanceRepository.findTop5ByPlayerIdOrderByPlayedAtDesc(playerId));
  }

  public PageResponse<PlayerTournamentStatsRow> tournamentStatsPageForPlayer(
      Long playerId, int page, int size) {
    get(playerId);
    return tournamentStatsPageForPlayerIds(List.of(playerId), page, size);
  }

  public List<PlayerRecentFormRow> recentFormForUser(Long userId) {
    List<Long> playerIds =
        playerRepository.findAllByUserId(userId).stream().map(PlayerEntity::getId).toList();
    if (playerIds.isEmpty()) {
      return List.of();
    }
    List<PlayerRecentPerformanceEntity> rows = new ArrayList<>();
    for (Long playerId : playerIds) {
      rows.addAll(recentPerformanceRepository.findTop5ByPlayerIdOrderByPlayedAtDesc(playerId));
    }
    return mapRecentFormRows(rows).stream().limit(5).toList();
  }

  private List<PlayerRecentFormRow> mapRecentFormRows(List<PlayerRecentPerformanceEntity> rows) {
    Map<Long, MatchEntity> matchCache = new HashMap<>();
    return rows.stream()
        .sorted(Comparator.comparing(PlayerRecentPerformanceEntity::getPlayedAt).reversed())
        .map(
            row -> {
              MatchEntity match =
                  matchCache.computeIfAbsent(
                      row.getMatchId(),
                      id ->
                          matchRepository
                              .findById(id)
                              .orElseThrow(
                                  () ->
                                      new ResponseStatusException(
                                          HttpStatus.NOT_FOUND, "Match not found")));
              String label = "Match #" + match.getMatchNumber();
              String tournamentName =
                  tournamentRepository
                      .findById(match.getTournamentId())
                      .map(TournamentEntity::getName)
                      .orElse("Tournament");
              return new PlayerRecentFormRow(
                  row.getMatchId(),
                  label,
                  tournamentName,
                  buildAwardResultText(match),
                  row.getRuns(),
                  row.getBalls(),
                  row.getBallsBowled(),
                  row.getWickets(),
                  row.getCatches(),
                  row.getStumpings(),
                  row.getRunOuts(),
                  row.getDismissal(),
                  row.getPlayedAt());
            })
        .toList();
  }

  public List<PlayerTournamentStatsRow> tournamentStatsForUser(Long userId) {
    return tournamentStatsPageForUser(userId, 0, Integer.MAX_VALUE).items();
  }

  public PageResponse<PlayerTournamentStatsRow> tournamentStatsPageForUser(
      Long userId, int page, int size) {
    List<Long> playerIds =
        playerRepository.findAllByUserId(userId).stream().map(PlayerEntity::getId).toList();
    if (playerIds.isEmpty()) {
      return new PageResponse<>(List.of(), page, size, 0, 0);
    }
    return tournamentStatsPageForPlayerIds(playerIds, page, size);
  }

  private PageResponse<PlayerTournamentStatsRow> tournamentStatsPageForPlayerIds(
      List<Long> playerIds, int page, int size) {
    List<PlayerTournamentStatsEntity> stats = tournamentStatsRepository.findByPlayerIdIn(playerIds);
    Map<Long, PlayerTournamentStatsRow> aggregated = new LinkedHashMap<>();
    for (PlayerTournamentStatsEntity row : stats) {
      aggregated.compute(
          row.getTournamentId(),
          (tid, existing) -> {
            String tName =
                tournamentRepository.findById(tid).map(TournamentEntity::getName).orElse("Tournament");
            if (existing == null) {
              TournamentEntity t = tournamentRepository.findById(tid).orElse(null);
              return new PlayerTournamentStatsRow(
                  tid,
                  tName,
                  t != null ? t.getSlug() : null,
                  1,
                  row.getRuns(),
                  row.getWickets(),
                  row.getFours(),
                  row.getSixes(),
                  row.getCatches(),
                  row.getStumpings(),
                  row.getRunOuts());
            }
            return new PlayerTournamentStatsRow(
                tid,
                tName,
                existing.tournamentSlug(),
                existing.matchesPlayed() + 1,
                existing.runs() + row.getRuns(),
                existing.wickets() + row.getWickets(),
                existing.fours() + row.getFours(),
                existing.sixes() + row.getSixes(),
                existing.catches() + row.getCatches(),
                existing.stumpings() + row.getStumpings(),
                existing.runOuts() + row.getRunOuts());
          });
    }
    List<PlayerTournamentStatsRow> all =
        aggregated.values().stream()
            .sorted(Comparator.comparing(PlayerTournamentStatsRow::tournamentName))
            .toList();
    int safeSize = Math.min(Math.max(size, 1), 50);
    int safePage = Math.max(page, 0);
    int from = Math.min(safePage * safeSize, all.size());
    int to = Math.min(from + safeSize, all.size());
    int totalPages = all.isEmpty() ? 0 : (int) Math.ceil((double) all.size() / safeSize);
    return new PageResponse<>(
        all.subList(from, to), safePage, safeSize, all.size(), totalPages);
  }

  private void recordRecentPerformances(
      MatchEntity match,
      CricketMatchState state,
      TournamentEntity tournament,
      Map<Long, Long> playerTeam,
      Set<Long> matchParticipants,
      Map<Long, PlayerFieldingStats.Credits> fielding) {
    Set<Long> recorded = new HashSet<>();
    for (Long playerId : matchParticipants) {
      CricketMatchState.PlayerInningsStats ps =
          state.getPlayerStats().getOrDefault(playerId, new CricketMatchState.PlayerInningsStats());
      PlayerFieldingStats.Credits fc =
          fielding.getOrDefault(playerId, PlayerFieldingStats.Credits.ZERO);
      saveRecentPerformanceRow(match, playerId, ps, fc);
      recorded.add(playerId);
    }
    for (Map.Entry<Long, CricketMatchState.PlayerInningsStats> entry :
        state.getPlayerStats().entrySet()) {
      if (recorded.contains(entry.getKey())) {
        continue;
      }
      CricketMatchState.PlayerInningsStats ps = entry.getValue();
      PlayerFieldingStats.Credits fc =
          fielding.getOrDefault(entry.getKey(), PlayerFieldingStats.Credits.ZERO);
      if (ps.getBalls() == 0 && ps.getBallsBowled() == 0 && fc.equals(PlayerFieldingStats.Credits.ZERO)) {
        continue;
      }
      saveRecentPerformanceRow(match, entry.getKey(), ps, fc);
    }
  }

  private void saveRecentPerformanceRow(
      MatchEntity match,
      Long playerId,
      CricketMatchState.PlayerInningsStats ps,
      PlayerFieldingStats.Credits fc) {
    PlayerRecentPerformanceEntity row = new PlayerRecentPerformanceEntity();
    row.setPlayerId(playerId);
    row.setMatchId(match.getId());
    row.setRuns(ps.getRuns());
    row.setBalls(ps.getBalls());
    row.setBallsBowled(ps.getBallsBowled());
    row.setWickets(ps.getWickets());
    row.setCatches(fc.catches());
    row.setStumpings(fc.stumpings());
    row.setRunOuts(fc.runOuts());
    if (ps.getBalls() > 0) {
      row.setDismissal(
          ps.isOut() || ps.isRetiredHurt()
              ? CricketDismissalUtils.formatDismissal(
                  ps,
                  (id, stored) ->
                      stored != null
                          ? stored
                          : playerRepository.findById(id).map(PlayerEntity::getName).orElse(null))
              : "did not bat");
    }
    row.setPlayedAt(match.getScheduledAt() != null ? match.getScheduledAt() : Instant.now());
    recentPerformanceRepository.save(row);
  }

  private Map<Long, Long> squadTeamMap(Long tournamentId) {
    Map<Long, Long> map = new HashMap<>();
    for (TournamentSquadEntity s : squadRepository.findByTournamentId(tournamentId)) {
      map.put(s.getPlayerId(), s.getTeamId());
    }
    return map;
  }

  /** Maps player id to team id for a tournament squad (empty when no squad rows). */
  public Map<Long, Long> tournamentSquadTeamMap(Long tournamentId) {
    return squadTeamMap(tournamentId);
  }

  private static void updateBestBowling(PlayerCareerStatsEntity cs, int wickets, int runsConceded) {
    if (wickets == 0) {
      return;
    }
    if (wickets > cs.getBestBowlingWickets()
        || (wickets == cs.getBestBowlingWickets() && runsConceded < cs.getBestBowlingRuns())) {
      cs.setBestBowlingWickets(wickets);
      cs.setBestBowlingRuns(runsConceded);
    }
  }

  private static void updateBestBowlingByBallType(
      PlayerCareerStatsByBallTypeEntity cs, int wickets, int runsConceded) {
    if (wickets == 0) {
      return;
    }
    if (wickets > cs.getBestBowlingWickets()
        || (wickets == cs.getBestBowlingWickets() && runsConceded < cs.getBestBowlingRuns())) {
      cs.setBestBowlingWickets(wickets);
      cs.setBestBowlingRuns(runsConceded);
    }
  }

  private PlayerCareerStatsByBallTypeEntity ensureCareerStatsByBallType(
      Long playerId, BallType ballType) {
    return careerStatsByBallTypeRepository
        .findByPlayerIdAndBallType(playerId, ballType)
        .orElseGet(
            () -> {
              PlayerCareerStatsByBallTypeEntity s = new PlayerCareerStatsByBallTypeEntity();
              s.setPlayerId(playerId);
              s.setBallType(ballType);
              return careerStatsByBallTypeRepository.save(s);
            });
  }

  private PlayerCareerStatsEntity ensureCareerStats(Long playerId) {
    return careerStatsRepository
        .findByPlayerId(playerId)
        .orElseGet(
            () -> {
              PlayerCareerStatsEntity s = new PlayerCareerStatsEntity();
              s.setPlayerId(playerId);
              return careerStatsRepository.save(s);
            });
  }

  private PlayerEntity requireOrgPlayer(Long orgId, Long playerId) {
    return playerRepository
        .findById(playerId)
        .filter(p -> p.getOrgId() != null && p.getOrgId().equals(orgId))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Player not found"));
  }

  private boolean canEditProfile(PlayerEntity player, Long userId) {
    if (userId == null) {
      return false;
    }
    if (player.getUserId() != null && player.getUserId().equals(userId)) {
      return player.getOrgId() == null;
    }
    if (player.getOrgId() != null) {
      return organizationService.isAdmin(player.getOrgId(), userId);
    }
    return false;
  }

  private boolean canClaimProfile(PlayerEntity player, Long userId) {
    return userId != null
        && player.getOrgId() != null
        && player.getUserId() == null;
  }

  private void linkUserIfPresent(PlayerEntity player, String linkUserEmail) {
    if (linkUserEmail == null || linkUserEmail.isBlank()) {
      return;
    }
    UserEntity user =
        userRepository
            .findByEmailIgnoreCase(linkUserEmail.trim())
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "No login account found for email: " + linkUserEmail.trim()));
    player.setUserId(user.getId());
  }

  private void applyRoles(
      PlayerEntity player, String primaryRole, String battingHand, String bowlingStyle) {
    if (primaryRole != null && !primaryRole.isBlank()) {
      player.setPrimaryRole(
          playerRoleService.normalize(PlayerRoleService.PRIMARY_ROLE, primaryRole));
    }
    if (battingHand != null && !battingHand.isBlank()) {
      player.setBattingHand(
          playerRoleService.normalize(PlayerRoleService.BATTING_HAND, battingHand));
    }
    if (bowlingStyle != null && !bowlingStyle.isBlank()) {
      player.setBowlingStyle(
          playerRoleService.normalize(PlayerRoleService.BOWLING_STYLE, bowlingStyle));
    }
  }

  public PlayerResponse toResponse(PlayerEntity player) {
    String linkedEmail = null;
    String avatarUrl = null;
    if (player.getUserId() != null) {
      var user = userRepository.findById(player.getUserId());
      linkedEmail = user.map(UserEntity::getEmail).orElse(null);
      avatarUrl = user.map(UserEntity::getAvatarUrl).orElse(null);
    }
    return new PlayerResponse(
        player.getId(),
        player.getOrgId(),
        player.getName(),
        player.getUserId(),
        linkedEmail,
        avatarUrl,
        player.getPrimaryRole(),
        playerRoleService.labelFor(PlayerRoleService.PRIMARY_ROLE, player.getPrimaryRole()),
        player.getBattingHand(),
        playerRoleService.labelFor(PlayerRoleService.BATTING_HAND, player.getBattingHand()),
        player.getBowlingStyle(),
        playerRoleService.labelFor(PlayerRoleService.BOWLING_STYLE, player.getBowlingStyle()));
  }

  public PlayerProfileResponse toProfileResponse(
      PlayerEntity player, Long viewerUserId, PlayerCareerStatsDto stats) {
    java.util.List<com.sportrealm.dto.PlayerBallTypeStatsDto> statsByBallType =
        careerStatsByBallTypeRepository.findAllByPlayerId(player.getId()).stream()
            .map(PlayerService::toBallTypeStatsDto)
            .collect(java.util.stream.Collectors.toList());
    return new PlayerProfileResponse(
        player.getId(),
        player.getOrgId(),
        player.getName(),
        player.getUserId(),
        player.getUserId() != null
            ? userRepository.findById(player.getUserId()).map(UserEntity::getEmail).orElse(null)
            : null,
        player.getUserId() != null
            ? userRepository.findById(player.getUserId()).map(UserEntity::getAvatarUrl).orElse(null)
            : null,
        player.getPrimaryRole(),
        playerRoleService.labelFor(PlayerRoleService.PRIMARY_ROLE, player.getPrimaryRole()),
        player.getBattingHand(),
        playerRoleService.labelFor(PlayerRoleService.BATTING_HAND, player.getBattingHand()),
        player.getBowlingStyle(),
        playerRoleService.labelFor(PlayerRoleService.BOWLING_STYLE, player.getBowlingStyle()),
        canEditProfile(player, viewerUserId),
        canClaimProfile(player, viewerUserId),
        stats,
        statsByBallType);
  }

  public PlayerProfileResponse toProfileResponse(PlayerEntity player, Long viewerUserId) {
    PlayerCareerStatsDto stats =
        player.getUserId() != null
            ? aggregateStatsForUser(player.getUserId())
            : toStatsDto(ensureCareerStats(player.getId()));
    return toProfileResponse(player, viewerUserId, stats);
  }

  static com.sportrealm.dto.PlayerBallTypeStatsDto toBallTypeStatsDto(
      PlayerCareerStatsByBallTypeEntity cs) {
    String bestBowling =
        cs.getBestBowlingWickets() > 0
            ? cs.getBestBowlingWickets() + "/" + cs.getBestBowlingRuns()
            : null;
    return new com.sportrealm.dto.PlayerBallTypeStatsDto(
        cs.getBallType() != null ? cs.getBallType().name() : null,
        cs.getMatchesPlayed(),
        cs.getMatchesWon(),
        cs.getMatchesLost(),
        cs.getMatchesTied(),
        cs.getRuns(),
        cs.getBallsFaced(),
        cs.getFours(),
        cs.getSixes(),
        cs.getDismissals(),
        cs.getHighestScore(),
        cs.getWickets(),
        cs.getBallsBowled(),
        cs.getRunsConceded(),
        bestBowling,
        cs.getCatches(),
        cs.getStumpings(),
        cs.getRunOuts(),
        cs.getMatchesAsCaptain(),
        cs.getTossesWonAsCaptain(),
        cs.getMatchesWonAsCaptain(),
        battingAverage(cs.getRuns(), cs.getDismissals()),
        strikeRate(cs.getRuns(), cs.getBallsFaced()),
        economy(cs.getRunsConceded(), cs.getBallsBowled()),
        bowlingAverage(cs.getRunsConceded(), cs.getWickets()));
  }

  static PlayerCareerStatsDto toStatsDto(PlayerCareerStatsEntity cs) {
    String bestBowling =
        cs.getBestBowlingWickets() > 0
            ? cs.getBestBowlingWickets() + "/" + cs.getBestBowlingRuns()
            : null;
    return new PlayerCareerStatsDto(
        cs.getMatchesPlayed(),
        cs.getMatchesWon(),
        cs.getMatchesLost(),
        cs.getMatchesTied(),
        cs.getRuns(),
        cs.getBallsFaced(),
        cs.getFours(),
        cs.getSixes(),
        cs.getDismissals(),
        cs.getHighestScore(),
        cs.getWickets(),
        cs.getBallsBowled(),
        cs.getRunsConceded(),
        bestBowling,
        cs.getAwards(),
        cs.getCatches(),
        cs.getStumpings(),
        cs.getRunOuts(),
        cs.getMatchesAsCaptain(),
        cs.getTossesWonAsCaptain(),
        cs.getMatchesWonAsCaptain(),
        battingAverage(cs.getRuns(), cs.getDismissals()),
        strikeRate(cs.getRuns(), cs.getBallsFaced()),
        economy(cs.getRunsConceded(), cs.getBallsBowled()),
        bowlingAverage(cs.getRunsConceded(), cs.getWickets()));
  }

  private static BigDecimal battingAverage(int runs, int dismissals) {
    if (dismissals == 0) {
      return runs > 0 ? BigDecimal.valueOf(runs).setScale(2, RoundingMode.HALF_UP) : null;
    }
    return BigDecimal.valueOf(runs)
        .divide(BigDecimal.valueOf(dismissals), 2, RoundingMode.HALF_UP);
  }

  private static BigDecimal strikeRate(int runs, int balls) {
    if (balls == 0) {
      return null;
    }
    return BigDecimal.valueOf(runs)
        .multiply(BigDecimal.valueOf(100))
        .divide(BigDecimal.valueOf(balls), 2, RoundingMode.HALF_UP);
  }

  private static BigDecimal economy(int runsConceded, int ballsBowled) {
    if (ballsBowled == 0) {
      return null;
    }
    return BigDecimal.valueOf(runsConceded)
        .multiply(BigDecimal.valueOf(6))
        .divide(BigDecimal.valueOf(ballsBowled), 2, RoundingMode.HALF_UP);
  }

  private static BigDecimal bowlingAverage(int runsConceded, int wickets) {
    if (wickets == 0) {
      return null;
    }
    return BigDecimal.valueOf(runsConceded)
        .divide(BigDecimal.valueOf(wickets), 2, RoundingMode.HALF_UP);
  }
}
