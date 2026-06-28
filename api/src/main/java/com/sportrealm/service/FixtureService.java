package com.sportrealm.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.MatchKind;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentTeamEntity;
import com.sportrealm.dto.CreateMatchRequest;
import com.sportrealm.dto.FixturePlanDto;
import com.sportrealm.dto.FixturePreviewResponse;
import com.sportrealm.dto.GenerateFixturesRequest;
import com.sportrealm.dto.GroupSettingsRequest;
import com.sportrealm.dto.ProposedMatchDto;
import com.sportrealm.dto.RegisteredTeamResponse;
import com.sportrealm.dto.UpdateMatchRequest;
import com.sportrealm.util.GroupCountUtils;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FixtureService {

  private static final ZoneId SCHEDULE_ZONE = ZoneId.of("Asia/Kolkata");

  private final MatchRepository matchRepository;
  private final TournamentTeamRepository tournamentTeamRepository;
  private final TournamentRepository tournamentRepository;
  private final TeamRepository teamRepository;
  private final TournamentService tournamentService;
  private final OrganizationService organizationService;
  private final ObjectMapper objectMapper;
  private final BracketService bracketService;
  private final TeamService teamService;

  public FixtureService(
      MatchRepository matchRepository,
      TournamentTeamRepository tournamentTeamRepository,
      TournamentRepository tournamentRepository,
      TeamRepository teamRepository,
      TournamentService tournamentService,
      OrganizationService organizationService,
      ObjectMapper objectMapper,
      BracketService bracketService,
      TeamService teamService) {
    this.matchRepository = matchRepository;
    this.tournamentTeamRepository = tournamentTeamRepository;
    this.tournamentRepository = tournamentRepository;
    this.teamRepository = teamRepository;
    this.tournamentService = tournamentService;
    this.organizationService = organizationService;
    this.objectMapper = objectMapper;
    this.bracketService = bracketService;
    this.teamService = teamService;
  }

  public FixturePlanDto getPlan(Long tournamentId, Long userId) {
    requireAdminForTournament(tournamentId, userId);
    return readPlan(tournamentService.get(tournamentId));
  }

  @Transactional
  public FixturePlanDto savePlan(
      Long tournamentId, Long userId, FixturePlanDto plan, boolean forceRebalanceGroups) {
    TournamentEntity tournament = tournamentService.get(tournamentId);
    organizationService.requireAdmin(tournament.getOrgId(), userId);
    FixturePlanDto previous = readPlan(tournament);
    normalizePlan(plan, tournamentId);
    tournament.setFixturePlanJson(writePlan(plan));
    tournamentRepository.save(tournament);
    if (forceRebalanceGroups && isGroupFormat(plan.getFormat())) {
      teamService.rebalanceGroups(tournamentId);
    } else if (isGroupFormat(plan.getFormat())
        && (!isGroupFormat(previous.getFormat()) || teamService.groupsNeedRebalance(tournamentId))) {
      teamService.rebalanceGroups(tournamentId);
    }
    return plan;
  }

  public FixturePlanDto savePlan(Long tournamentId, Long userId, FixturePlanDto plan) {
    return savePlan(tournamentId, userId, plan, false);
  }

  @Transactional
  public List<RegisteredTeamResponse> updateGroupSettings(
      Long tournamentId, Long userId, GroupSettingsRequest request) {
    requireAdminForTournament(tournamentId, userId);
    TournamentEntity tournament = tournamentService.get(tournamentId);
    FixturePlanDto plan = readPlan(tournament);
    if (!isGroupFormat(plan.getFormat())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Choose a group-stage fixture format before assigning groups");
    }

    boolean changed = false;
    int teamCount = tournamentTeamRepository.findByTournamentId(tournamentId).size();
    if (request != null && request.groupCount() != null) {
      int requested = request.groupCount();
      if (requested > 0 && !GroupCountUtils.isConfiguredGroupCountValid(teamCount, requested)) {
        throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "With "
                + teamCount
                + " teams, at most "
                + GroupCountUtils.maxAllowedGroups(teamCount)
                + " groups are allowed (minimum "
                + GroupCountUtils.MIN_TEAMS_PER_GROUP
                + " teams per group)");
      }
      plan.setGroupCount(requested);
      normalizePlan(plan, tournamentId);
      tournament.setFixturePlanJson(writePlan(plan));
      tournamentRepository.save(tournament);
      changed = true;
    }

    if (request != null
        && (Boolean.TRUE.equals(request.shuffle()) || changed)) {
      teamService.rebalanceGroups(tournamentId);
    }

    return teamService.listRegisteredTeams(tournamentId);
  }

  public FixturePreviewResponse preview(Long tournamentId, Long userId) {
    requireAdminForTournament(tournamentId, userId);
    TournamentEntity tournament = tournamentService.get(tournamentId);
    FixturePlanDto plan = readPlan(tournament);
    List<ProposedMatchDto> proposed = buildProposedMatches(tournament, plan, false);
    return new FixturePreviewResponse(plan.getFormat(), proposed.size(), proposed);
  }

  @Transactional
  public List<MatchEntity> generateFixtures(
      Long tournamentId, Long userId, GenerateFixturesRequest request) {
    TournamentEntity tournament = tournamentService.get(tournamentId);
    organizationService.requireAdmin(tournament.getOrgId(), userId);

    FixturePlanDto plan = readPlan(tournament);
    if (request != null && request.format() != null && !request.format().isBlank()) {
        plan.setFormat(request.format().trim().toUpperCase());
      }

    plan.setAutoSchedule(false);

    if (FixturePlanDto.MANUAL.equals(plan.getFormat())) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Manual format: add matches individually, do not auto-generate");
    }

    long registeredTeamCount = tournamentTeamRepository.findByTournamentId(tournamentId).size();
    if (registeredTeamCount < 2) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Register at least 2 teams before generating fixtures (currently " + registeredTeamCount + ").");
    }

    List<MatchEntity> existing =
        matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId);
    boolean replace = request != null && Boolean.TRUE.equals(request.replaceExisting());
    if (!existing.isEmpty() && !replace) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT,
          "Fixtures already exist. Pass replaceExisting=true to regenerate, or add matches manually.");
    }
    if (replace && !existing.isEmpty()) {
      assertCanReplace(existing);
      matchRepository.deleteAll(existing);
    }

    if (isGroupFormat(plan.getFormat())) {
      teamService.rebalanceGroups(tournamentId);
    }

    normalizePlan(plan, tournamentId);
    List<ProposedMatchDto> proposed = buildProposedMatches(tournament, plan, false);
    if (proposed.isEmpty() && FixturePlanDto.KNOCKOUT.equals(plan.getFormat())) {
      List<MatchEntity> bracket =
          bracketService.generateKnockoutBracket(
              tournamentId, userId, bracketService.registeredTeamIds(tournamentId));
      tournament.setFixturePlanJson(writePlan(plan));
      tournamentRepository.save(tournament);
      return bracket;
    }
    if (proposed.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No fixtures to generate for this format");
    }

    List<MatchEntity> saved = new ArrayList<>();
    for (ProposedMatchDto p : proposed) {
      saved.add(saveProposed(tournament, p));
    }
    tournament.setFixturePlanJson(writePlan(plan));
    tournamentRepository.save(tournament);
    return saved;
  }

  /** Backward-compatible entry point. */
  @Transactional
  public List<MatchEntity> generateRoundRobin(Long tournamentId, Long userId) {
    return generateFixtures(tournamentId, userId, null);
  }

  @Transactional
  public MatchEntity createMatch(Long tournamentId, Long userId, CreateMatchRequest request) {
    TournamentEntity tournament = tournamentService.get(tournamentId);
    organizationService.requireAdmin(tournament.getOrgId(), userId);
    requireRegistered(tournamentId, request.homeTeamId());
    requireRegistered(tournamentId, request.awayTeamId());
    if (request.homeTeamId().equals(request.awayTeamId())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Home and away must differ");
    }

    MatchEntity match = new MatchEntity();
    match.setTournamentId(tournamentId);
    match.setMatchKind(MatchKind.TOURNAMENT);
    match.setHomeTeamId(request.homeTeamId());
    match.setAwayTeamId(request.awayTeamId());
    match.setRound(request.round() != null && !request.round().isBlank() ? request.round().trim() : "League");
    match.setGroupName(blankToNull(request.groupName()));
    match.setMatchNumber(
        request.matchNumber() != null && request.matchNumber() > 0
            ? request.matchNumber()
            : nextMatchNumber(tournamentId));
    match.setScheduledAt(request.scheduledAt());
    match.setVenue(
        request.venue() != null && !request.venue().isBlank() ? request.venue().trim() : null);
    return matchRepository.save(match);
  }

  @Transactional
  public MatchEntity updateMatch(
      Long tournamentId, Long matchId, Long userId, UpdateMatchRequest request) {
    TournamentEntity tournament = tournamentService.get(tournamentId);
    organizationService.requireAdmin(tournament.getOrgId(), userId);
    MatchEntity match = requireTournamentMatch(tournamentId, matchId);
    assertEditable(match);

    if (request.homeTeamId() != null) {
      requireRegistered(tournamentId, request.homeTeamId());
      match.setHomeTeamId(request.homeTeamId());
    }
    if (request.awayTeamId() != null) {
      requireRegistered(tournamentId, request.awayTeamId());
      match.setAwayTeamId(request.awayTeamId());
    }
    if (match.getHomeTeamId().equals(match.getAwayTeamId())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Home and away must differ");
    }
    if (request.round() != null) {
      match.setRound(request.round().isBlank() ? "League" : request.round().trim());
    }
    if (request.groupName() != null) {
      match.setGroupName(blankToNull(request.groupName()));
    }
    if (request.matchNumber() != null && request.matchNumber() > 0) {
      match.setMatchNumber(request.matchNumber());
    }
    if (request.scheduledAt() != null) {
      match.setScheduledAt(request.scheduledAt());
    }
    if (request.venue() != null) {
      match.setVenue(request.venue().isBlank() ? null : request.venue().trim());
    }
    return matchRepository.save(match);
  }

  @Transactional
  public void deleteMatch(Long tournamentId, Long matchId, Long userId) {
    TournamentEntity tournament = tournamentService.get(tournamentId);
    organizationService.requireAdmin(tournament.getOrgId(), userId);
    MatchEntity match = requireTournamentMatch(tournamentId, matchId);
    if (match.getStatus() != MatchStatus.SCHEDULED) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Only scheduled matches can be deleted");
    }
    matchRepository.delete(match);
  }

  private List<ProposedMatchDto> buildProposedMatches(
      TournamentEntity tournament, FixturePlanDto plan, boolean applySchedule) {
    List<TournamentTeamEntity> entries =
        tournamentTeamRepository.findByTournamentId(tournament.getId());
    if (entries.size() < 2 && !FixturePlanDto.KNOCKOUT.equals(plan.getFormat())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Need at least 2 teams");
    }

    List<ProposedMatchDto> raw =
        switch (plan.getFormat()) {
          case FixturePlanDto.GROUP_ROUND_ROBIN, FixturePlanDto.GROUP_THEN_KNOCKOUT ->
              groupRoundRobin(tournament, entries);
          case FixturePlanDto.KNOCKOUT -> List.of();
          case FixturePlanDto.MANUAL -> List.of();
          default -> singleRoundRobin(tournament, entries);
        };

    if (!applySchedule || raw.isEmpty()) {
      return raw;
    }
    return applySchedule(tournament, plan, raw);
  }

  private List<ProposedMatchDto> singleRoundRobin(
      TournamentEntity tournament, List<TournamentTeamEntity> entries) {
    List<ProposedMatchDto> out = new ArrayList<>();
    int matchNum = 1;
    for (int i = 0; i < entries.size(); i++) {
      for (int j = i + 1; j < entries.size(); j++) {
        out.add(
            pair(
                tournament,
                entries.get(i),
                entries.get(j),
                "League",
                entries.get(i).getGroupName(),
                matchNum++));
      }
    }
    return out;
  }

  private List<ProposedMatchDto> groupRoundRobin(
      TournamentEntity tournament, List<TournamentTeamEntity> entries) {
    Map<String, List<TournamentTeamEntity>> byGroup = new LinkedHashMap<>();
    for (TournamentTeamEntity e : entries) {
      String g = normalizeGroup(e.getGroupName());
      byGroup.computeIfAbsent(g, k -> new ArrayList<>()).add(e);
    }
    List<ProposedMatchDto> out = new ArrayList<>();
    int matchNum = 1;
    for (Map.Entry<String, List<TournamentTeamEntity>> group : byGroup.entrySet()) {
      List<TournamentTeamEntity> groupTeams = group.getValue();
      if (groupTeams.size() < 2) {
        continue;
      }
      for (int i = 0; i < groupTeams.size(); i++) {
        for (int j = i + 1; j < groupTeams.size(); j++) {
          out.add(
              pair(
                  tournament,
                  groupTeams.get(i),
                  groupTeams.get(j),
                  "Group " + group.getKey(),
                  group.getKey(),
                  matchNum++));
        }
      }
    }
    if (out.isEmpty()) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Each group needs at least 2 teams for group round robin");
    }
    return out;
  }

  private List<ProposedMatchDto> knockoutFirstRound(
      TournamentEntity tournament, List<TournamentTeamEntity> entries) {
    List<Long> teamIds = entries.stream().map(TournamentTeamEntity::getTeamId).toList();
    int n = teamIds.size();
    if (n < 2) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Need at least 2 teams for knockout");
    }
    String roundLabel = knockoutRoundLabel(n);
    List<ProposedMatchDto> out = new ArrayList<>();
    int matchNum = 1;
    for (int i = 0; i + 1 < n; i += 2) {
      TournamentTeamEntity home = entries.get(i);
      TournamentTeamEntity away = entries.get(i + 1);
      out.add(pair(tournament, home, away, roundLabel, null, matchNum++));
    }
    return out;
  }

  private static String knockoutRoundLabel(int teamCount) {
    if (teamCount >= 16) {
      return "Round of 16";
    }
    if (teamCount >= 8) {
      return "Quarter-final";
    }
    if (teamCount >= 4) {
      return "Semi-final";
    }
    return "Final";
  }

  private ProposedMatchDto pair(
      TournamentEntity tournament,
      TournamentTeamEntity home,
      TournamentTeamEntity away,
      String round,
      String groupName,
      int matchNumber) {
    TeamEntity h = teamRepository.findById(home.getTeamId()).orElseThrow();
    TeamEntity a = teamRepository.findById(away.getTeamId()).orElseThrow();
    return new ProposedMatchDto(
        h.getId(),
        h.getName(),
        a.getId(),
        a.getName(),
        round,
        groupName,
        matchNumber,
        null,
        null);
  }

  private List<ProposedMatchDto> applySchedule(
      TournamentEntity tournament, FixturePlanDto plan, List<ProposedMatchDto> matches) {
    LocalDate start =
        tournament.getStartDate() != null ? tournament.getStartDate() : LocalDate.now(SCHEDULE_ZONE);
    LocalDate end = tournament.getEndDate() != null ? tournament.getEndDate() : start.plusWeeks(4);
    LocalTime dayStart = parseTime(plan.getDefaultStartTime());
    int perDay = Math.max(1, plan.getMatchesPerDay());
    int spacing = Math.max(60, plan.getMatchSpacingMinutes());
    List<String> venues = resolveVenues(tournament, plan);

    List<ProposedMatchDto> scheduled = new ArrayList<>();
    LocalDate day = start;
    int slot = 0;
    int venueIdx = 0;

    for (ProposedMatchDto m : matches) {
      while (day.isAfter(end)) {
        day = end;
        break;
      }
      int daySlot = slot % perDay;
      if (slot > 0 && daySlot == 0) {
        day = day.plusDays(1);
        if (day.isAfter(end)) {
          day = end;
        }
      }
      ZonedDateTime zdt = ZonedDateTime.of(day, dayStart, SCHEDULE_ZONE).plusMinutes((long) daySlot * spacing);
      String venue = venues.isEmpty() ? m.venue() : venues.get(venueIdx % venues.size());
      venueIdx++;
      scheduled.add(
          new ProposedMatchDto(
              m.homeTeamId(),
              m.homeTeamName(),
              m.awayTeamId(),
              m.awayTeamName(),
              m.round(),
              m.groupName(),
              m.matchNumber(),
              zdt.toInstant(),
              venue));
      slot++;
    }
    return scheduled;
  }

  private MatchEntity saveProposed(TournamentEntity tournament, ProposedMatchDto p) {
    MatchEntity m = new MatchEntity();
    m.setTournamentId(tournament.getId());
    m.setHomeTeamId(p.homeTeamId());
    m.setAwayTeamId(p.awayTeamId());
    m.setRound(p.round());
    m.setGroupName(p.groupName());
    m.setMatchNumber(p.matchNumber());
    m.setScheduledAt(p.scheduledAt());
    m.setVenue(p.venue());
    return matchRepository.save(m);
  }

  private FixturePlanDto readPlan(TournamentEntity tournament) {
    if (tournament.getFixturePlanJson() == null || tournament.getFixturePlanJson().isBlank()) {
      return new FixturePlanDto();
    }
    try {
      FixturePlanDto plan =
          objectMapper.readValue(tournament.getFixturePlanJson(), FixturePlanDto.class);
      normalizePlan(plan, tournament.getId());
      return plan;
    } catch (JsonProcessingException e) {
      return new FixturePlanDto();
    }
  }

  private String writePlan(FixturePlanDto plan) {
    try {
      return objectMapper.writeValueAsString(plan);
    } catch (JsonProcessingException e) {
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save fixture plan");
    }
  }

  private void normalizePlan(FixturePlanDto plan, Long tournamentId) {
    if (plan.getFormat() == null || plan.getFormat().isBlank()) {
      plan.setFormat(FixturePlanDto.SINGLE_ROUND_ROBIN);
    } else {
      plan.setFormat(plan.getFormat().trim().toUpperCase());
    }
    if (plan.getMatchesPerDay() < 1) {
      plan.setMatchesPerDay(2);
    }
    if (plan.getDefaultStartTime() == null || plan.getDefaultStartTime().isBlank()) {
      plan.setDefaultStartTime("10:00");
    }
    if (plan.getVenues() == null) {
      plan.setVenues(new ArrayList<>());
    }
    if (plan.getGroupCount() < 0) {
      plan.setGroupCount(0);
    }
    plan.setAutoSchedule(false);
    if (plan.getGroupCount() > GroupCountUtils.MAX_GROUPS_CAP) {
      plan.setGroupCount(GroupCountUtils.MAX_GROUPS_CAP);
    }

    int teamCount =
        tournamentId != null
            ? tournamentTeamRepository.findByTournamentId(tournamentId).size()
            : 0;
    if (teamCount >= GroupCountUtils.MIN_TEAMS_PER_GROUP && plan.getGroupCount() > 0) {
      int maxGroups = GroupCountUtils.maxAllowedGroups(teamCount);
      if (plan.getGroupCount() > maxGroups) {
        plan.setGroupCount(maxGroups);
      }
    }

    if (FixturePlanDto.GROUP_THEN_KNOCKOUT.equals(plan.getFormat())
        && teamCount >= GroupCountUtils.MIN_TEAMS_PER_GROUP) {
      int groups = GroupCountUtils.resolveGroupCount(teamCount, plan.getGroupCount());
      int maxAdvance = GroupCountUtils.maxAdvancePerGroup(teamCount, groups);
      if (plan.getAdvancePerGroup() < 1) {
        plan.setAdvancePerGroup(1);
      } else if (plan.getAdvancePerGroup() > maxAdvance) {
        plan.setAdvancePerGroup(maxAdvance);
      }
    } else if (plan.getAdvancePerGroup() < 1) {
      plan.setAdvancePerGroup(1);
    }
  }

  private static boolean isGroupFormat(String format) {
    return FixturePlanDto.GROUP_ROUND_ROBIN.equals(format)
        || FixturePlanDto.GROUP_THEN_KNOCKOUT.equals(format);
  }

  private static List<String> resolveVenues(TournamentEntity tournament, FixturePlanDto plan) {
    List<String> venues = new ArrayList<>();
    for (String v : plan.getVenues()) {
      if (v != null && !v.isBlank()) {
        venues.add(v.trim());
      }
    }
    return venues;
  }

  private static String defaultVenue(TournamentEntity tournament, FixturePlanDto plan) {
    if (plan != null && plan.getVenues() != null && !plan.getVenues().isEmpty()) {
      return plan.getVenues().get(0);
    }
    return null;
  }

  private static LocalTime parseTime(String raw) {
    try {
      return LocalTime.parse(raw.trim());
    } catch (Exception e) {
      return LocalTime.of(10, 0);
    }
  }

  private static String normalizeGroup(String groupName) {
    if (groupName == null || groupName.isBlank()) {
      return "A";
    }
    return groupName.trim().toUpperCase();
  }

  private int nextMatchNumber(Long tournamentId) {
    return matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId).stream()
            .mapToInt(MatchEntity::getMatchNumber)
            .max()
            .orElse(0)
        + 1;
  }

  private void requireRegistered(Long tournamentId, Long teamId) {
    if (!tournamentTeamRepository.existsByTournamentIdAndTeamId(tournamentId, teamId)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Team is not registered in this tournament");
    }
  }

  private MatchEntity requireTournamentMatch(Long tournamentId, Long matchId) {
    MatchEntity match =
        matchRepository
            .findById(matchId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
    if (!Objects.equals(match.getTournamentId(), tournamentId)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found in this tournament");
    }
    return match;
  }

  private static void assertEditable(MatchEntity match) {
    if (match.getStatus() != MatchStatus.SCHEDULED) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Only scheduled matches can be edited");
    }
  }

  private static void assertCanReplace(List<MatchEntity> existing) {
    for (MatchEntity m : existing) {
      if (m.getStatus() != MatchStatus.SCHEDULED) {
        throw new ResponseStatusException(
            HttpStatus.CONFLICT,
            "Cannot regenerate: some matches are already live or completed");
      }
    }
  }

  private void requireAdminForTournament(Long tournamentId, Long userId) {
    TournamentEntity t = tournamentService.get(tournamentId);
    organizationService.requireAdmin(t.getOrgId(), userId);
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }
}
