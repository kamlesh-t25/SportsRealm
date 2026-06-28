package com.sportrealm.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.domain.BallType;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.MatchKind;
import com.sportrealm.domain.MatchOfficialEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.domain.TeamMemberEntity;
import com.sportrealm.domain.TeamMemberStatus;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.dto.AssignScorerByEmailRequest;
import com.sportrealm.dto.AssignScorerRequest;
import com.sportrealm.dto.MatchDetailResponse;
import com.sportrealm.dto.MatchMvpRow;
import com.sportrealm.dto.MatchResponse;
import com.sportrealm.dto.MatchScorerResponse;
import com.sportrealm.dto.MatchSquadResponse;
import com.sportrealm.dto.MatchSummaryResponse;
import com.sportrealm.dto.PlayingXiStatusResponse;
import com.sportrealm.dto.SetPlayingXiRequest;
import com.sportrealm.dto.SquadPlayerResponse;
import com.sportrealm.dto.RescheduleMatchRequest;
import com.sportrealm.dto.ScorerCandidateResponse;
import com.sportrealm.dto.TossRequest;
import com.sportrealm.repository.MatchOfficialRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.TeamMemberRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.UserRepository;
import com.sportrealm.sport.cricket.CricketMatchState;
import com.sportrealm.util.CricketNameUtils;
import com.sportrealm.util.MatchMotmResolver;
import com.sportrealm.util.MatchMvpCalculator;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MatchService {

  private static final Logger log = LoggerFactory.getLogger(MatchService.class);

  public static final String SCORER_ACCESS_DENIED = "Not assigned as scorer";
  public static final String SCORER_ACCESS_DENIED_CODE = "SCORER_ACCESS_DENIED";

  private final MatchRepository matchRepository;
  private final MatchOfficialRepository officialRepository;
  private final TeamRepository teamRepository;
  private final TournamentService tournamentService;
  private final OrganizationService organizationService;
  private final ScoringService scoringService;
  private final LiveScoreService liveScoreService;
  private final PlayerRepository playerRepository;
  private final PlayerService playerService;
  private final TeamMemberRepository teamMemberRepository;
  private final TournamentRepository tournamentRepository;
  private final ScorecardService scorecardService;
  private final NotificationService notificationService;
  private final UserRepository userRepository;
  private final MatchRulesService matchRulesService;
  private final PlayingXiService playingXiService;

  public MatchService(
      MatchRepository matchRepository,
      MatchOfficialRepository officialRepository,
      TeamRepository teamRepository,
      TournamentService tournamentService,
      OrganizationService organizationService,
      ScoringService scoringService,
      LiveScoreService liveScoreService,
      PlayerRepository playerRepository,
      PlayerService playerService,
      TeamMemberRepository teamMemberRepository,
      TournamentRepository tournamentRepository,
      ScorecardService scorecardService,
      NotificationService notificationService,
      UserRepository userRepository,
      MatchRulesService matchRulesService,
      PlayingXiService playingXiService) {
    this.matchRepository = matchRepository;
    this.officialRepository = officialRepository;
    this.teamRepository = teamRepository;
    this.tournamentService = tournamentService;
    this.organizationService = organizationService;
    this.scoringService = scoringService;
    this.liveScoreService = liveScoreService;
    this.playerRepository = playerRepository;
    this.playerService = playerService;
    this.teamMemberRepository = teamMemberRepository;
    this.tournamentRepository = tournamentRepository;
    this.scorecardService = scorecardService;
    this.notificationService = notificationService;
    this.userRepository = userRepository;
    this.matchRulesService = matchRulesService;
    this.playingXiService = playingXiService;
  }

  public PlayingXiStatusResponse getPlayingXiStatus(Long matchId) {
    return playingXiService.getStatus(matchId);
  }

  @Transactional
  public PlayingXiStatusResponse savePlayingXi(
      Long matchId, Long userId, SetPlayingXiRequest request) {
    requireScorer(matchId, userId);
    MatchEntity match = get(matchId);
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    CricketMatchState state = scoringService.loadOrInitState(match, t);
    return playingXiService.save(matchId, request, state);
  }

  public MatchDetailResponse getPublicDetail(Long matchId, Long userId) {
    MatchEntity match = get(matchId);
    TournamentEntity tournament = tournamentService.get(match.getTournamentId());
    boolean published = tournament.getStatus() != TournamentStatus.DRAFT;
    if (!published) {
      if (userId == null) {
        throw new ResponseStatusException(
            HttpStatus.FORBIDDEN,
            "This match is not available yet. The tournament has not been published.");
      }
      requireMatchReadAccess(match, userId);
    }
    TeamEntity home = resolveTeamOrPlaceholder(match.getHomeTeamId());
    TeamEntity away = resolveTeamOrPlaceholder(match.getAwayTeamId());
    CricketMatchState state =
        match.getHomeTeamId() != null && match.getAwayTeamId() != null
            ? scoringService.loadOrInitState(match, tournament)
            : new CricketMatchState();
    TeamScores scores = buildTeamScores(match, state);

    int totalMatches =
        matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournament.getId()).size();

    Long firstBattingId = resolveFirstBattingTeamId(match, state);
    boolean homeBattingFirst =
        match.getHomeTeamId() != null && home.getId().equals(firstBattingId);

    String motmName = null;
    if (match.getMotmPlayerId() != null) {
      motmName =
          playerRepository.findById(match.getMotmPlayerId()).map(p -> p.getName()).orElse(null);
    }

    BallType effectiveBallType = matchRulesService.effectiveBallType(match, tournament);
    List<MatchMvpRow> matchMvp =
        match.getStatus() == MatchStatus.COMPLETED
            ? buildMatchMvp(match, home, away, state)
            : List.of();

    return new MatchDetailResponse(
        match.getId(),
        tournament.getId(),
        tournament.getName(),
        tournament.getSlug(),
        match.getMatchNumber(),
        totalMatches,
        formatLabel(tournament.getOversPerInnings()),
        tournament.getOversPerInnings(),
        match.getScheduledAt(),
        match.getVenue(),
        effectiveBallType,
        match.getStatus(),
        teamSide(home, scores.home(), homeBattingFirst),
        teamSide(away, scores.away(), !homeBattingFirst),
        buildTossLine(match, home, away),
        buildResultText(match, home, away, state, tournament.getTiePoints()),
        buildStatusLine(match, state),
        match.getMotmPlayerId(),
        motmName,
        listScorers(match.getId()),
        state,
        scorecardService.buildScorecard(match, tournament.getOversPerInnings(), state),
        match.getHomeTeamId() != null
            ? scorecardService.buildSquad(match, home.getId())
            : emptySquad(home),
        match.getAwayTeamId() != null
            ? scorecardService.buildSquad(match, away.getId())
            : emptySquad(away),
        matchMvp,
        published);
  }

  public List<MatchMvpRow> buildMatchMvp(
      MatchEntity match, TeamEntity home, TeamEntity away, CricketMatchState state) {
    if (state == null || state.getPlayerStats() == null || state.getPlayerStats().isEmpty()) {
      return List.of();
    }
    Map<Long, Long> playerTeams = playerTeamMapForMatch(match, home, away);
    Long winnerTeamId =
        match.getWinnerTeamId() != null ? match.getWinnerTeamId() : state.getWinnerTeamId();

    List<MatchMvpRow> rows = new ArrayList<>();
    for (Map.Entry<Long, CricketMatchState.PlayerInningsStats> entry :
        state.getPlayerStats().entrySet()) {
      CricketMatchState.PlayerInningsStats stats = entry.getValue();
      if (!MatchMvpCalculator.participated(stats)) {
        continue;
      }
      int points = MatchMvpCalculator.fromInningsStats(stats);
      Long playerId = entry.getKey();
      Long teamId = playerTeams.get(playerId);
      if (teamId == null) {
        continue;
      }
      String teamName = teamId.equals(home.getId()) ? home.getName() : away.getName();
      String teamShortName =
          teamId.equals(home.getId())
              ? (home.getShortName() != null
                  ? home.getShortName()
                  : CricketNameUtils.shortName(home.getName()))
              : (away.getShortName() != null
                  ? away.getShortName()
                  : CricketNameUtils.shortName(away.getName()));
      String name =
          stats.getName() != null
              ? stats.getName()
              : playerRepository.findById(playerId).map(p -> p.getName()).orElse("Player");
      rows.add(
          new MatchMvpRow(
              0,
              playerId,
              name,
              CricketNameUtils.shortName(name),
              teamId,
              teamName,
              teamShortName,
              points,
              stats.getRuns(),
              stats.getBalls(),
              stats.getWickets(),
              stats.getBallsBowled(),
              winnerTeamId != null && winnerTeamId.equals(teamId)));
    }
    rows.sort(
        Comparator.comparingInt(MatchMvpRow::mvpPoints)
            .reversed()
            .thenComparing(MatchMvpRow::runs, Comparator.reverseOrder())
            .thenComparing(MatchMvpRow::wickets, Comparator.reverseOrder()));
    List<MatchMvpRow> ranked = new ArrayList<>();
    for (int i = 0; i < rows.size(); i++) {
      MatchMvpRow row = rows.get(i);
      ranked.add(
          new MatchMvpRow(
              i + 1,
              row.playerId(),
              row.playerName(),
              row.playerShortName(),
              row.teamId(),
              row.teamName(),
              row.teamShortName(),
              row.mvpPoints(),
              row.runs(),
              row.balls(),
              row.wickets(),
              row.ballsBowled(),
              row.winningTeam()));
    }
    return ranked;
  }

  private Map<Long, Long> playerTeamMapForMatch(MatchEntity match, TeamEntity home, TeamEntity away) {
    Map<Long, Long> fromLineup = new LinkedHashMap<>();
    if (home.getId() != null) {
      for (var player : playerService.lineupFromTeamMembers(home.getId())) {
        fromLineup.put(player.id(), home.getId());
      }
    }
    if (away.getId() != null) {
      for (var player : playerService.lineupFromTeamMembers(away.getId())) {
        fromLineup.put(player.id(), away.getId());
      }
    }

    Map<Long, Long> fromSquad = new LinkedHashMap<>();
    if (match.getTournamentId() != null) {
      fromSquad.putAll(playerService.tournamentSquadTeamMap(match.getTournamentId()));
    }

    Map<Long, Long> fromXi = new LinkedHashMap<>();
    if (match.getId() != null && home.getId() != null) {
      for (Long playerId : playingXiService.playerIdsForTeam(match.getId(), home.getId())) {
        fromXi.put(playerId, home.getId());
      }
    }
    if (match.getId() != null && away.getId() != null) {
      for (Long playerId : playingXiService.playerIdsForTeam(match.getId(), away.getId())) {
        fromXi.put(playerId, away.getId());
      }
    }

    Map<Long, Long> merged = new LinkedHashMap<>(fromLineup);
    fromSquad.forEach(merged::putIfAbsent);
    fromXi.forEach(merged::put);
    return merged;
  }

  private static MatchSquadResponse emptySquad(TeamEntity team) {
    return new MatchSquadResponse(
        team.getId(), team.getName(), team.getShortName(), List.of());
  }

  private TeamEntity resolveTeamOrPlaceholder(Long teamId) {
    if (teamId == null) {
      TeamEntity placeholder = new TeamEntity();
      placeholder.setId(0L);
      placeholder.setName("TBD");
      placeholder.setShortName("TBD");
      return placeholder;
    }
    return teamRepository.findById(teamId).orElseThrow();
  }

  private static MatchDetailResponse.TeamSide teamSide(
      TeamEntity team, String scoreText, boolean battingFirst) {
    return new MatchDetailResponse.TeamSide(
        team.getId(),
        team.getName(),
        team.getShortName() != null ? team.getShortName() : team.getName(),
        team.getLogoUrl(),
        scoreText != null ? scoreText : "",
        battingFirst);
  }

  private static Long resolveFirstBattingTeamId(MatchEntity match, CricketMatchState state) {
    if (state.getInnings1BattingTeamId() != null) {
      return state.getInnings1BattingTeamId();
    }
    if (state.getTossWinnerTeamId() != null && state.getTossChoice() != null) {
      if ("BAT".equals(state.getTossChoice())) {
        return state.getTossWinnerTeamId();
      }
      return state.getTossWinnerTeamId().equals(match.getHomeTeamId())
          ? match.getAwayTeamId()
          : match.getHomeTeamId();
    }
    if (match.getTossWinnerTeamId() != null && match.getTossChoice() != null) {
      if (match.getTossChoice() == MatchEntity.TossChoice.BAT) {
        return match.getTossWinnerTeamId();
      }
      return match.getTossWinnerTeamId().equals(match.getHomeTeamId())
          ? match.getAwayTeamId()
          : match.getHomeTeamId();
    }
    return match.getHomeTeamId();
  }

  private static String buildTossLine(MatchEntity match, TeamEntity home, TeamEntity away) {
    Long winnerId = match.getTossWinnerTeamId();
    MatchEntity.TossChoice choice = match.getTossChoice();
    if (winnerId == null || choice == null) {
      return null;
    }
    String winnerName = winnerId.equals(home.getId()) ? home.getName() : away.getName();
    String elected = choice == MatchEntity.TossChoice.BAT ? "bat" : "bowl";
    return winnerName + " won the toss and elected to " + elected;
  }

  public List<MatchResponse> listByTournament(Long tournamentId, Long userId) {
    TournamentEntity t = tournamentService.get(tournamentId);
    organizationService.requireMember(t.getOrgId(), userId);
    return matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId).stream()
        .map(this::toResponse)
        .toList();
  }

  public void requirePublicMatch(MatchEntity match, Long userId) {
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    if (t.getStatus() != TournamentStatus.DRAFT) {
      return;
    }
    if (userId != null) {
      if (organizationService.canAccessOrg(t.getOrgId(), userId)) {
        return;
      }
      requireMatchReadAccess(match, userId);
      return;
    }
    throw new ResponseStatusException(
        HttpStatus.FORBIDDEN,
        "This match is not available yet. The tournament has not been published.");
  }

  /** @deprecated use {@link #requirePublicMatch(MatchEntity, Long)} */
  public void requirePublicMatch(MatchEntity match) {
    requirePublicMatch(match, null);
  }

  public MatchResponse getResponse(Long matchId, Long userId) {
    MatchEntity match = get(matchId);
    requireMatchReadAccess(match, userId);
    return toResponse(match, userId);
  }

  public void requireMatchReadAccess(MatchEntity match, Long userId) {
    if (userId == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
    }
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    if (t.getStatus() != TournamentStatus.DRAFT) {
      return;
    }
    if (organizationService.canAccessOrg(t.getOrgId(), userId)) {
      return;
    }
    if (officialRepository.existsByMatchIdAndUserId(match.getId(), userId)) {
      return;
    }
    Set<Long> teamIds = teamIdsForUser(userId);
    if (match.getHomeTeamId() != null && teamIds.contains(match.getHomeTeamId())) {
      return;
    }
    if (match.getAwayTeamId() != null && teamIds.contains(match.getAwayTeamId())) {
      return;
    }
    throw new ResponseStatusException(
        HttpStatus.FORBIDDEN, "This match is not available yet. The tournament has not been published.");
  }

  public MatchResponse getResponse(Long matchId) {
    return toResponse(get(matchId));
  }

  public MatchEntity get(Long matchId) {
    return matchRepository
        .findById(matchId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
  }

  @Transactional
  public void assignScorer(Long matchId, Long userId, AssignScorerRequest request) {
    MatchEntity match = get(matchId);
    requireScorerManagement(match, userId);
    requireMatchNotCompleted(match);
    setScorerInternal(match, request.userId());
  }

  @Transactional
  public void assignScorerByEmail(Long matchId, Long userId, AssignScorerByEmailRequest request) {
    MatchEntity match = get(matchId);
    requireScorerManagement(match, userId);
    requireMatchNotCompleted(match);
    var scorer =
        userRepository
            .findByEmailIgnoreCase(request.email().trim())
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "No login account for: " + request.email().trim()));
    setScorerInternal(match, scorer.getId());
  }

  @Transactional
  public void setScorer(MatchEntity match, Long scorerUserId) {
    setScorerInternal(match, scorerUserId);
  }

  public List<ScorerCandidateResponse> searchScorerCandidates(
      Long tournamentId, Long userId, String query) {
    TournamentEntity t = tournamentService.get(tournamentId);
    organizationService.requireAdmin(t.getOrgId(), userId);
    return searchScorerCandidatesInternal(query);
  }

  public List<ScorerCandidateResponse> searchScorerCandidatesForMatch(
      Long matchId, Long userId, String query) {
    MatchEntity match = get(matchId);
    requireScorerManagement(match, userId);
    return searchScorerCandidatesInternal(query);
  }

  private List<ScorerCandidateResponse> searchScorerCandidatesInternal(String query) {
    String q = query == null ? "" : query.trim();
    if (q.length() < 2) {
      return List.of();
    }
    return userRepository.searchByEmailOrDisplayName(q, PageRequest.of(0, 10)).stream()
        .map(u -> new ScorerCandidateResponse(u.getId(), u.getEmail(), u.getDisplayName()))
        .toList();
  }

  public void requireScorerManagement(MatchEntity match, Long userId) {
    if (userId == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in required");
    }
    if (match.getStatus() != MatchStatus.SCHEDULED) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Scorer can only be changed before the match goes live");
    }
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    if (organizationService.isAdmin(t.getOrgId(), userId)) {
      return;
    }
    if (match.getMatchKind() == MatchKind.FRIENDLY && isActiveTeamMember(match, userId)) {
      return;
    }
    throw new ResponseStatusException(
        HttpStatus.FORBIDDEN, "Organizer or a team member on this friendly match required");
  }

  public boolean canManageScorerAssignment(MatchEntity match, Long userId) {
    if (userId == null || match.getStatus() != MatchStatus.SCHEDULED) {
      return false;
    }
    try {
      requireScorerManagement(match, userId);
      return true;
    } catch (ResponseStatusException ex) {
      return false;
    }
  }

  private boolean isActiveTeamMember(MatchEntity match, Long userId) {
    return isActiveMemberOfTeam(match.getHomeTeamId(), userId)
        || isActiveMemberOfTeam(match.getAwayTeamId(), userId);
  }

  private boolean isActiveMemberOfTeam(Long teamId, Long userId) {
    if (teamId == null) {
      return false;
    }
    return teamMemberRepository
        .findByTeamIdAndUserId(teamId, userId)
        .filter(m -> m.getStatus() == TeamMemberStatus.ACTIVE)
        .isPresent();
  }

  private void requireMatchNotCompleted(MatchEntity match) {
    if (match.getStatus() == MatchStatus.COMPLETED) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Completed matches cannot be modified");
    }
  }

  private void setScorerInternal(MatchEntity match, Long scorerUserId) {
    officialRepository.deleteByMatchIdAndRole(match.getId(), "SCORER");
    MatchOfficialEntity official = new MatchOfficialEntity();
    official.setMatchId(match.getId());
    official.setUserId(scorerUserId);
    official.setRole("SCORER");
    officialRepository.save(official);
    notificationService.notifyScorerAssigned(match, scorerUserId);
  }

  @Transactional
  public CricketMatchState recordToss(Long matchId, Long userId, TossRequest request) {
    return scoringService.recordToss(matchId, userId, request);
  }

  public void requireScorer(Long matchId, Long userId) {
    if (userId == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in required");
    }
    MatchEntity match = get(matchId);
    if (!canScoreMatch(match, userId)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, SCORER_ACCESS_DENIED);
    }
  }

  public boolean canScoreMatch(MatchEntity match, Long userId) {
    if (userId == null) {
      return false;
    }
    if (officialRepository.existsByMatchIdAndUserId(match.getId(), userId)) {
      return true;
    }
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    return organizationService.isAdmin(t.getOrgId(), userId);
  }

  /** Assigns player of the match from MVP index when the result is confirmed. */
  @Transactional
  public void autoAssignManOfTheMatch(MatchEntity match, CricketMatchState state) {
    if (state.isAbandonedMatch() || match.getMotmPlayerId() != null) {
      return;
    }
    TeamEntity home = resolveTeamOrPlaceholder(match.getHomeTeamId());
    TeamEntity away = resolveTeamOrPlaceholder(match.getAwayTeamId());
    List<MatchMvpRow> ranked = buildMatchMvp(match, home, away, state);
    String resultType =
        match.getResultType() != null ? match.getResultType() : state.getResultType();
    Long winnerTeamId =
        match.getWinnerTeamId() != null ? match.getWinnerTeamId() : state.getWinnerTeamId();
    Optional<Long> playerId = MatchMotmResolver.resolvePlayerId(ranked, resultType, winnerTeamId);
    if (playerId.isEmpty()) {
      return;
    }
    match.setMotmPlayerId(playerId.get());
    matchRepository.save(match);
    playerService.awardManOfTheMatch(playerId.get());
  }

  @EventListener(ApplicationReadyEvent.class)
  @Transactional
  public void backfillMissingMotmForCompletedMatches() {
    for (MatchEntity match : matchRepository.findByStatusAndMotmPlayerIdIsNull(MatchStatus.COMPLETED)) {
      try {
        if (match.getFinalizedAt() == null) {
          match.setFinalizedAt(Instant.now());
          matchRepository.save(match);
        }
        TournamentEntity tournament = tournamentService.get(match.getTournamentId());
        CricketMatchState state = scoringService.loadOrInitState(match, tournament);
        autoAssignManOfTheMatch(match, state);
      } catch (Exception e) {
        log.warn("Could not backfill MOTM for match {}: {}", match.getId(), e.getMessage());
      }
    }
  }

  public List<MatchResponse> listMine(Long userId) {
    Set<Long> matchIds = new LinkedHashSet<>();
    Set<Long> teamIds = teamIdsForUser(userId);
    if (!teamIds.isEmpty()) {
      matchRepository.findInvolvingTeams(teamIds).forEach(m -> matchIds.add(m.getId()));
    }
    officialRepository.findByUserId(userId).stream()
        .map(MatchOfficialEntity::getMatchId)
        .forEach(matchIds::add);
    if (matchIds.isEmpty()) {
      return List.of();
    }
    return matchRepository.findAllById(matchIds).stream()
        .sorted(
            Comparator.comparing(MatchEntity::getScheduledAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt(MatchEntity::getMatchNumber))
        .map(this::toResponse)
        .toList();
  }

  public List<MatchSummaryResponse> listLiveSummaries(
      Long tournamentId, boolean mineOnly, Long userId) {
    return listSummaries("live", tournamentId, mineOnly, userId);
  }

  public List<MatchSummaryResponse> listSummaries(
      String period, Long tournamentId, boolean mineOnly, Long userId) {
    List<MatchEntity> matches =
        mineOnly && userId != null
            ? loadUserCandidateMatches(period, tournamentId, userId)
            : loadPublicCandidateMatches(period, tournamentId);
    return matches.stream().map(this::toMatchSummary).toList();
  }

  private List<MatchEntity> loadPublicCandidateMatches(String period, Long tournamentId) {
    List<MatchEntity> matches = loadPublicMatches(tournamentId);
    return applyPeriodFilter(matches, period, tournamentId, true);
  }

  private List<MatchEntity> loadUserCandidateMatches(
      String period, Long tournamentId, Long userId) {
    Set<Long> mineMatchIds =
        listMine(userId).stream()
            .map(MatchResponse::id)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    if (mineMatchIds.isEmpty()) {
      return List.of();
    }
    List<MatchEntity> matches = matchRepository.findAllById(mineMatchIds);
    if (tournamentId != null) {
      matches =
          matches.stream().filter(m -> tournamentId.equals(m.getTournamentId())).toList();
    }
    return applyPeriodFilter(matches, period, tournamentId, false);
  }

  private List<MatchEntity> loadPublicMatches(Long tournamentId) {
    if (tournamentId != null) {
      TournamentEntity tournament = tournamentService.get(tournamentId);
      if (tournament.getStatus() == TournamentStatus.DRAFT) {
        return List.of();
      }
      return matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId);
    }
    return matchRepository.findPublicMatches();
  }

  private List<MatchEntity> applyPeriodFilter(
      List<MatchEntity> matches, String period, Long tournamentId, boolean augmentFromRedis) {
    String p = period == null || period.isBlank() ? "all" : period.trim().toLowerCase();
    Set<Long> redisLiveIds = liveScoreService.getLiveMatchIds();
    if ("live".equals(p) && augmentFromRedis) {
      matches = augmentWithRedisLiveMatches(matches, tournamentId, redisLiveIds);
    }
    List<MatchEntity> filtered =
        switch (p) {
          case "live" ->
              matches.stream().filter(m -> isEffectivelyLive(m, redisLiveIds)).toList();
          case "upcoming" ->
              matches.stream()
                  .filter(
                      m ->
                          m.getStatus() == MatchStatus.SCHEDULED
                              && !isEffectivelyLive(m, redisLiveIds))
                  .toList();
          case "completed" ->
              matches.stream().filter(m -> m.getStatus() == MatchStatus.COMPLETED).toList();
          default -> matches;
        };
    return sortMatches(filtered, p);
  }

  private List<MatchEntity> augmentWithRedisLiveMatches(
      List<MatchEntity> matches, Long tournamentId, Set<Long> redisLiveIds) {
    if (redisLiveIds.isEmpty()) {
      return matches;
    }
    Set<Long> knownIds = matches.stream().map(MatchEntity::getId).collect(Collectors.toSet());
    List<Long> missing =
        redisLiveIds.stream().filter(id -> !knownIds.contains(id)).toList();
    if (missing.isEmpty()) {
      return matches;
    }
    List<MatchEntity> extra =
        matchRepository.findAllById(missing).stream()
            .filter(m -> isPublishedMatch(m, tournamentId))
            .toList();
    if (extra.isEmpty()) {
      return matches;
    }
    List<MatchEntity> merged = new ArrayList<>(matches);
    merged.addAll(extra);
    return merged;
  }

  private boolean isPublishedMatch(MatchEntity match, Long tournamentId) {
    if (tournamentId != null && !tournamentId.equals(match.getTournamentId())) {
      return false;
    }
    TournamentEntity tournament = tournamentService.get(match.getTournamentId());
    return tournament.getStatus() != TournamentStatus.DRAFT;
  }

  private boolean isEffectivelyLive(MatchEntity match, Set<Long> redisLiveIds) {
    if (isLiveEntityStatus(match.getStatus())) {
      return true;
    }
    if (redisLiveIds.contains(match.getId())) {
      return true;
    }
    if (match.getStatus() != MatchStatus.SCHEDULED) {
      return false;
    }
    return scoringService.isLiveScoringStatus(match);
  }

  private static boolean isLiveEntityStatus(MatchStatus status) {
    return status == MatchStatus.LIVE
        || status == MatchStatus.STOPPED
        || status == MatchStatus.INNINGS_BREAK
        || status == MatchStatus.SUPER_OVER_BREAK
        || status == MatchStatus.RESULT_PENDING;
  }

  private static List<MatchEntity> sortMatches(List<MatchEntity> matches, String period) {
    Comparator<MatchEntity> bySchedule =
        Comparator.comparing(MatchEntity::getScheduledAt, Comparator.nullsLast(Comparator.naturalOrder()));
    return switch (period) {
      case "upcoming" ->
          matches.stream()
              .sorted(bySchedule.thenComparingInt(MatchEntity::getMatchNumber))
              .toList();
      case "live" ->
          matches.stream().sorted(Comparator.comparingInt(MatchEntity::getMatchNumber)).toList();
      case "completed" ->
          matches.stream()
              .sorted(
                  Comparator.comparing(MatchEntity::getScheduledAt, Comparator.nullsLast(Comparator.reverseOrder()))
                      .thenComparing(Comparator.comparingInt(MatchEntity::getMatchNumber).reversed()))
              .toList();
      default ->
          matches.stream()
              .sorted(
                  Comparator.comparingInt(MatchService::statusRank)
                      .thenComparing(bySchedule)
                      .thenComparingInt(MatchEntity::getMatchNumber))
              .toList();
    };
  }

  private static int statusRank(MatchEntity m) {
    return switch (m.getStatus()) {
      case LIVE, STOPPED, INNINGS_BREAK, SUPER_OVER_BREAK, RESULT_PENDING -> 0;
      case SCHEDULED -> 1;
      case COMPLETED -> 2;
      default -> 3;
    };
  }

  public MatchSummaryResponse toMatchSummary(MatchEntity match) {
    TeamEntity home = resolveTeamOrPlaceholder(match.getHomeTeamId());
    TeamEntity away = resolveTeamOrPlaceholder(match.getAwayTeamId());
    TournamentEntity tournament = tournamentService.get(match.getTournamentId());
    CricketMatchState state = scoringService.loadOrInitState(match, tournament);
    TeamScores scores = buildTeamScores(match, state);
    String resultText = buildResultText(match, home, away, state, tournament.getTiePoints());
    String statusLine =
        match.getStatus() == MatchStatus.COMPLETED && resultText != null
            ? resultText
            : buildStatusLine(match, state);

    return new MatchSummaryResponse(
        match.getId(),
        match.getTournamentId(),
        tournament.getName(),
        tournament.getSlug(),
        match.getHomeTeamId(),
        home.getName(),
        home.getShortName(),
        home.getLogoUrl(),
        scores.home(),
        match.getAwayTeamId(),
        away.getName(),
        away.getShortName(),
        away.getLogoUrl(),
        scores.away(),
        match.getRound(),
        match.getMatchNumber(),
        match.getStatus(),
        match.getScheduledAt(),
        match.getVenue(),
        tournament.getOversPerInnings(),
        formatLabel(tournament.getOversPerInnings()),
        statusLine,
        resultText);
  }

  private record TeamScores(String home, String away) {}

  private static TeamScores buildTeamScores(MatchEntity match, CricketMatchState state) {
    Long homeId = match.getHomeTeamId();
    boolean started =
        state.isMatchStarted()
            || state.isInningsStarted()
            || state.getInnings() > 0
            || Set.of("LIVE", "STOPPED", "INNINGS_BREAK", "SUPER_OVER_BREAK", "RESULT_PENDING", "COMPLETED")
                .contains(state.getStatus());

    if (!started) {
      return new TeamScores("", "");
    }

    if (state.getInnings1BattingTeamId() == null) {
      if (homeId != null && homeId.equals(state.getBattingTeamId())) {
        return new TeamScores(state.scoreDisplay(), "Yet to bat");
      }
      if (match.getAwayTeamId() != null && match.getAwayTeamId().equals(state.getBattingTeamId())) {
        return new TeamScores("Yet to bat", state.scoreDisplay());
      }
      return new TeamScores("", "");
    }

    boolean homeBattedFirst = homeId.equals(state.getInnings1BattingTeamId());
    String inn1 =
        formatInningsLine(
            state.getInnings1Runs(),
            state.getInnings1Wickets(),
            state.getInnings1Overs(),
            state.getInnings1Balls());

    if (state.getInnings() <= 1 && "LIVE".equals(state.getStatus())) {
      if (homeBattedFirst && homeId.equals(state.getBattingTeamId())) {
        return new TeamScores(state.scoreDisplay(), "Yet to bat");
      }
      if (!homeBattedFirst && match.getAwayTeamId().equals(state.getBattingTeamId())) {
        return new TeamScores("Yet to bat", state.scoreDisplay());
      }
    }

    if (homeBattedFirst) {
      String awayScore =
          state.getInnings() >= 2
                  || "COMPLETED".equals(state.getStatus())
                  || "RESULT_PENDING".equals(state.getStatus())
                  || state.isSuperOverRequired()
              ? formatMainInnings2Line(state)
              : "Yet to bat";
      return new TeamScores(inn1, awayScore);
    }
    String homeScore =
        state.getInnings() >= 2
                || "COMPLETED".equals(state.getStatus())
                || "RESULT_PENDING".equals(state.getStatus())
                || state.isSuperOverRequired()
            ? formatMainInnings2Line(state)
            : "Yet to bat";
    return new TeamScores(homeScore, inn1);
  }

  private static String formatMainInnings2Line(CricketMatchState state) {
    if (state.isSuperOverRequired() && state.getMainInnings2BattingTeamId() != null) {
      return formatInningsLine(
          state.getMainInnings2Runs(),
          state.getMainInnings2Wickets(),
          state.getMainInnings2Overs(),
          state.getMainInnings2Balls());
    }
    return state.scoreDisplay();
  }

  private static String formatInningsLine(int runs, int wickets, int overs, int balls) {
    return runs + "/" + wickets + " (" + overs + "." + balls + ")";
  }

  private static String formatLabel(int overs) {
    if (overs == 20) {
      return "T20";
    }
    if (overs == 50) {
      return "ODI";
    }
    if (overs == 10) {
      return "T10";
    }
    return overs + " overs";
  }

  private static String buildStatusLine(MatchEntity match, CricketMatchState state) {
    return switch (match.getStatus()) {
      case LIVE -> state.isSuperOverActive() ? superOverStatusLine(state) : "Live";
      case STOPPED ->
          state.getPauseReason() != null && !state.getPauseReason().isBlank()
              ? "Stopped · " + state.getPauseReason()
              : "Stopped";
      case INNINGS_BREAK -> "Innings break";
      case SUPER_OVER_BREAK -> superOverBreakLine(state);
      case RESULT_PENDING -> "Confirm result";
      case COMPLETED -> "Result";
      case SCHEDULED ->
          match.getScheduledAt() != null
              ? "Starts " + formatScheduleLine(match.getScheduledAt())
              : "Match has not started yet";
      default -> match.getStatus().name();
    };
  }

  private static String superOverBreakLine(CricketMatchState state) {
    if (state.getSuperOverHalf() == 0) {
      String attempt = state.getSuperOverNumber() > 1 ? " (attempt " + state.getSuperOverNumber() + ")" : "";
      return "Super over" + attempt + " · main match tied";
    }
    return "Super over · "
        + state.getSuperOverFirstRuns()
        + "/"
        + state.getSuperOverFirstWickets()
        + " — second innings pending";
  }

  private static String superOverStatusLine(CricketMatchState state) {
    String attempt = state.getSuperOverNumber() > 1 ? " #" + state.getSuperOverNumber() : "";
    return "Super over" + attempt + " · innings " + state.getSuperOverHalf();
  }

  private static String formatScheduleLine(Instant at) {
    ZoneId zone = ZoneId.systemDefault();
    LocalDate date = at.atZone(zone).toLocalDate();
    LocalDate today = LocalDate.now(zone);
    DateTimeFormatter timeFmt = DateTimeFormatter.ofPattern("h:mm a");
    String timeStr = at.atZone(zone).format(timeFmt);
    if (date.equals(today)) {
      return "Today · " + timeStr;
    }
    if (date.equals(today.plusDays(1))) {
      return "Tomorrow · " + timeStr;
    }
    DateTimeFormatter dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM");
    return date.format(dateFmt) + " · " + timeStr;
  }

  private static String buildResultText(
      MatchEntity match, TeamEntity home, TeamEntity away, CricketMatchState state, int tiePoints) {
    if (match.getStatus() != MatchStatus.COMPLETED
        && match.getStatus() != MatchStatus.RESULT_PENDING
        && !"COMPLETED".equals(state.getStatus())
        && !"RESULT_PENDING".equals(state.getStatus())) {
      return null;
    }
    String resultType = match.getResultType() != null ? match.getResultType() : state.getResultType();
    if ("TIE".equals(resultType) && state.isSuperOverRequired() && match.getStatus() != MatchStatus.COMPLETED) {
      return "Match tied — super over pending";
    }
    if ("TIE".equals(resultType)) {
      if (!state.isSuperOverRequired()) {
        return "Match tied · "
            + tiePoints
            + " point"
            + (tiePoints == 1 ? "" : "s")
            + " each";
      }
      return "Match tied";
    }
    Long winnerId = match.getWinnerTeamId() != null ? match.getWinnerTeamId() : state.getWinnerTeamId();
    if (winnerId == null) {
      return "Match completed";
    }
    String winnerName = winnerId.equals(home.getId()) ? home.getName() : away.getName();
    Integer margin = match.getMargin() != null ? match.getMargin() : state.getMargin();
    String marginUnit = match.getMarginUnit() != null ? match.getMarginUnit() : state.getMarginUnit();
    if ("WIN_SUPER_OVER".equals(resultType)) {
      String attempt =
          state.getSuperOverNumber() > 1 ? " (super over " + state.getSuperOverNumber() + ")" : "";
      return winnerName + " won the super over" + attempt;
    }
    if (margin == null || marginUnit == null) {
      return winnerName + " won";
    }
    if ("WICKETS".equalsIgnoreCase(marginUnit)) {
      return winnerName + " won by " + margin + " wicket" + (margin == 1 ? "" : "s");
    }
    return winnerName + " won by " + margin + " runs";
  }

  @Transactional
  public MatchResponse reschedule(Long matchId, Long userId, RescheduleMatchRequest request) {
    MatchEntity match = get(matchId);
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    requireScheduleAccess(t.getOrgId(), matchId, userId);
    if (match.getStatus() == MatchStatus.COMPLETED) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Completed matches cannot be rescheduled");
    }
    if (request.scheduledAt() != null) {
      match.setScheduledAt(request.scheduledAt());
    }
    if (request.venue() != null) {
      match.setVenue(request.venue().isBlank() ? null : request.venue().trim());
    }
    matchRepository.save(match);
    notificationService.notifyMatchRescheduled(match);
    return toResponse(match);
  }

  public void requireScheduleAccessForMatch(MatchEntity match, Long userId) {
    TournamentEntity t = tournamentService.get(match.getTournamentId());
    requireScheduleAccess(t.getOrgId(), match.getId(), userId);
  }

  private void requireScheduleAccess(Long orgId, Long matchId, Long userId) {
    if (organizationService.isAdmin(orgId, userId)) {
      return;
    }
    if (officialRepository.findByMatchIdAndUserId(matchId, userId).isPresent()) {
      return;
    }
    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Organizer or assigned scorer required");
  }

  private Set<Long> teamIdsForUser(Long userId) {
    Set<Long> teamIds = new LinkedHashSet<>();
    teamRepository.findByCreatedByUserIdAndDeletedAtIsNullOrderByNameAsc(userId).forEach(t -> teamIds.add(t.getId()));
    teamMemberRepository
        .findByUserIdAndStatusOrderByCreatedAtDesc(userId, TeamMemberStatus.ACTIVE)
        .stream()
        .map(TeamMemberEntity::getTeamId)
        .filter(this::isActiveTeamId)
        .forEach(teamIds::add);
    return teamIds;
  }

  private boolean isActiveTeamId(Long teamId) {
    return teamRepository.findById(teamId).filter(t -> !t.isDeleted()).isPresent();
  }

  public MatchResponse toResponse(MatchEntity match) {
    return toResponse(match, null);
  }

  public MatchResponse toResponse(MatchEntity match, Long userId) {
    String homeName =
        match.getHomeTeamId() == null
            ? "TBD"
            : teamRepository.findById(match.getHomeTeamId()).map(t -> t.getName()).orElse("Home");
    String awayName =
        match.getAwayTeamId() == null
            ? "TBD"
            : teamRepository.findById(match.getAwayTeamId()).map(t -> t.getName()).orElse("Away");
    String motmName = null;
    if (match.getMotmPlayerId() != null) {
      motmName = playerRepository.findById(match.getMotmPlayerId()).map(p -> p.getName()).orElse(null);
    }
    return new MatchResponse(
        match.getId(),
        match.getTournamentId(),
        match.getMatchKind(),
        match.getBallType(),
        matchRulesService.effectiveBallType(match, tournamentService.get(match.getTournamentId())),
        match.getHomeTeamId(),
        homeName,
        match.getAwayTeamId(),
        awayName,
        match.getRound(),
        match.getGroupName(),
        match.getMatchNumber(),
        match.getScheduledAt(),
        match.getVenue(),
        match.getStatus(),
        match.getMotmPlayerId(),
        motmName,
        listScorers(match.getId()),
        canManageScorerAssignment(match, userId),
        canScoreMatch(match, userId),
        playingXiService.getStatus(match.getId()));
  }

  private List<MatchScorerResponse> listScorers(Long matchId) {
    List<MatchScorerResponse> scorers = new ArrayList<>();
    for (MatchOfficialEntity official : officialRepository.findByMatchId(matchId)) {
      userRepository
          .findById(official.getUserId())
          .ifPresent(
              u ->
                  scorers.add(
                      new MatchScorerResponse(u.getId(), u.getEmail(), u.getDisplayName())));
    }
    return scorers;
  }
}
