package com.sportrealm.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.PlayerEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.domain.TeamJoinPolicy;
import com.sportrealm.domain.TeamMemberEntity;
import com.sportrealm.domain.TeamMemberRole;
import com.sportrealm.domain.TeamMemberStatus;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.domain.TournamentTeamEntity;
import com.sportrealm.domain.UserEntity;
import com.sportrealm.dto.AddTeamMemberRequest;
import com.sportrealm.dto.CreateTeamRequest;
import com.sportrealm.dto.PageResponse;
import com.sportrealm.dto.RegisterTeamRequest;
import com.sportrealm.dto.RegisteredTeamResponse;
import com.sportrealm.dto.TeamJoinRequestResponse;
import com.sportrealm.dto.TeamMemberResponse;
import com.sportrealm.dto.TeamPublicMemberRow;
import com.sportrealm.dto.TeamPublicProfileResponse;
import com.sportrealm.dto.TeamResponse;
import com.sportrealm.dto.UpdateTeamRequest;
import com.sportrealm.dto.UserSearchResult;
import com.sportrealm.util.GroupCountUtils;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.TeamMemberRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.TournamentSquadRepository;
import com.sportrealm.repository.TournamentStandingRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import com.sportrealm.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TeamService {

  private final TeamRepository teamRepository;
  private final TeamMemberRepository teamMemberRepository;
  private final TournamentTeamRepository tournamentTeamRepository;
  private final TournamentRepository tournamentRepository;
  private final TournamentSquadRepository tournamentSquadRepository;
  private final MatchRepository matchRepository;
  private final TournamentStandingRepository standingRepository;
  private final UserRepository userRepository;
  private final PlayerRepository playerRepository;
  private final PlayerRoleService playerRoleService;
  private final StandingsService standingsService;
  private final ObjectMapper objectMapper;

  public TeamService(
      TeamRepository teamRepository,
      TeamMemberRepository teamMemberRepository,
      TournamentTeamRepository tournamentTeamRepository,
      TournamentRepository tournamentRepository,
      TournamentSquadRepository tournamentSquadRepository,
      MatchRepository matchRepository,
      TournamentStandingRepository standingRepository,
      UserRepository userRepository,
      PlayerRepository playerRepository,
      PlayerRoleService playerRoleService,
      StandingsService standingsService,
      ObjectMapper objectMapper) {
    this.teamRepository = teamRepository;
    this.teamMemberRepository = teamMemberRepository;
    this.tournamentTeamRepository = tournamentTeamRepository;
    this.tournamentRepository = tournamentRepository;
    this.tournamentSquadRepository = tournamentSquadRepository;
    this.matchRepository = matchRepository;
    this.standingRepository = standingRepository;
    this.userRepository = userRepository;
    this.playerRepository = playerRepository;
    this.playerRoleService = playerRoleService;
    this.standingsService = standingsService;
    this.objectMapper = objectMapper;
  }

  @Transactional
  public TeamResponse create(Long userId, CreateTeamRequest request) {
    return create(userId, null, request);
  }

  @Transactional
  public TeamResponse create(Long userId, Long orgId, CreateTeamRequest request) {
    String name = request.name().trim();
    if (teamRepository.existsByNameIgnoreCaseAndDeletedAtIsNull(name)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Team name already taken");
    }
    TeamEntity team = new TeamEntity();
    team.setName(name);
    team.setShortName(deriveShortName(name, request.shortName()));
    team.setCreatedByUserId(userId);
    team.setOrgId(orgId);
    team.setJoinPolicy(TeamJoinPolicy.APPROVAL);
    if (request.logoUrl() != null && !request.logoUrl().isBlank()) {
      team.setLogoUrl(request.logoUrl().trim());
    }
    teamRepository.save(team);

    TeamMemberEntity captain = new TeamMemberEntity();
    captain.setTeamId(team.getId());
    captain.setUserId(userId);
    captain.setStatus(TeamMemberStatus.ACTIVE);
    captain.setRole(TeamMemberRole.CAPTAIN);
    teamMemberRepository.save(captain);

    return toResponse(team, userId);
  }

  public List<TeamResponse> listMine(Long userId) {
    Set<Long> teamIds = new LinkedHashSet<>();
    teamRepository.findByCreatedByUserIdAndDeletedAtIsNullOrderByNameAsc(userId).forEach(t -> teamIds.add(t.getId()));
    teamMemberRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, TeamMemberStatus.ACTIVE)
        .forEach(m -> teamIds.add(m.getTeamId()));
    teamMemberRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, TeamMemberStatus.PENDING)
        .forEach(m -> teamIds.add(m.getTeamId()));
    if (teamIds.isEmpty()) {
      return List.of();
    }
    return teamRepository.findByIdInAndDeletedAtIsNullOrderByNameAsc(teamIds).stream()
        .map(t -> toResponse(t, userId))
        .toList();
  }

  public List<TeamResponse> listByOrg(Long orgId, Long userId) {
    return teamRepository.findByOrgIdAndDeletedAtIsNullOrderByNameAsc(orgId).stream()
        .map(t -> toResponse(t, userId))
        .toList();
  }

  public PageResponse<TeamResponse> listMineSection(Long userId, String section, int page, int size) {
    List<TeamResponse> filtered = filterMineSection(listMine(userId), section);
    return paginate(filtered, page, size);
  }

  public PageResponse<TeamResponse> searchPaged(
      String query, Long userId, int page, int size, Long excludeTournamentId) {
    List<TeamResponse> all = search(query, userId);
    if (excludeTournamentId != null) {
      Set<Long> registered =
          tournamentTeamRepository.findByTournamentId(excludeTournamentId).stream()
              .map(TournamentTeamEntity::getTeamId)
              .collect(Collectors.toSet());
      all = all.stream().filter(t -> !registered.contains(t.id())).toList();
    }
    return paginate(all, page, size);
  }

  private static List<TeamResponse> filterMineSection(List<TeamResponse> teams, String section) {
    if ("owned".equalsIgnoreCase(section)) {
      return teams.stream().filter(TeamResponse::isCaptain).toList();
    }
    if ("joined".equalsIgnoreCase(section)) {
      return teams.stream()
          .filter(t -> !t.isCaptain() && "ACTIVE".equals(t.myStatus()))
          .toList();
    }
    return teams;
  }

  private static PageResponse<TeamResponse> paginate(List<TeamResponse> items, int page, int size) {
    int safeSize = Math.max(1, Math.min(size, 50));
    int safePage = Math.max(0, page);
    long total = items.size();
    int totalPages = Math.max(1, (int) Math.ceil((double) total / safeSize));
    if (safePage >= totalPages) {
      safePage = Math.max(0, totalPages - 1);
    }
    int from = safePage * safeSize;
    int to = Math.min(from + safeSize, items.size());
    List<TeamResponse> slice = from >= items.size() ? List.of() : items.subList(from, to);
    return new PageResponse<>(slice, safePage, safeSize, total, totalPages);
  }

  public List<TeamResponse> search(String query, Long userId) {
    String q = query == null ? "" : query.trim();
    if (q.length() < 2) {
      return List.of();
    }
    return teamRepository.findByNameContainingIgnoreCaseAndDeletedAtIsNullOrderByNameAsc(q).stream()
        .map(t -> toResponse(t, userId))
        .toList();
  }

  @Transactional
  public TeamResponse join(Long teamId, Long userId) {
    TeamEntity team = getActive(teamId);
    if (team.getCreatedByUserId().equals(userId)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "You are already the team captain");
    }
    var existing = teamMemberRepository.findByTeamIdAndUserId(teamId, userId);
    if (existing.isPresent()) {
      TeamMemberStatus status = existing.get().getStatus();
      if (status == TeamMemberStatus.ACTIVE) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "You are already on this team");
      }
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Join request already pending");
    }

    TeamMemberEntity member = new TeamMemberEntity();
    member.setTeamId(teamId);
    member.setUserId(userId);
    member.setRole(TeamMemberRole.MEMBER);
    member.setStatus(TeamMemberStatus.PENDING);
    teamMemberRepository.save(member);
    return toResponse(team, userId);
  }

  @Transactional
  public TeamMemberResponse addMemberByEmail(Long teamId, Long captainUserId, AddTeamMemberRequest request) {
    requireCaptain(teamId, captainUserId);
    TeamEntity team = getActive(teamId);
    UserEntity user =
        userRepository
            .findByEmailIgnoreCase(request.email().trim())
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "No SportRealm account found for this email"));
    if (user.getId().equals(captainUserId)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You are already the team captain");
    }
    if (user.getId().equals(team.getCreatedByUserId())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Captain is already on this team");
    }

    var existing = teamMemberRepository.findByTeamIdAndUserId(teamId, user.getId());
    if (existing.isPresent()) {
      TeamMemberEntity member = existing.get();
      if (member.getStatus() == TeamMemberStatus.ACTIVE) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Player is already on this team");
      }
      member.setStatus(TeamMemberStatus.ACTIVE);
      member.setRole(TeamMemberRole.MEMBER);
      return toMemberResponse(member);
    }

    TeamMemberEntity member = new TeamMemberEntity();
    member.setTeamId(teamId);
    member.setUserId(user.getId());
    member.setRole(TeamMemberRole.MEMBER);
    member.setStatus(TeamMemberStatus.ACTIVE);
    teamMemberRepository.save(member);
    return toMemberResponse(member);
  }

  public List<UserSearchResult> searchUsersForInvite(Long userId, String query) {
    return searchUsersForInvitePaged(userId, query, 0, 10).items();
  }

  public PageResponse<UserSearchResult> searchUsersForInvitePaged(
      Long userId, String query, int page, int size) {
    String q = query == null ? "" : query.trim();
    if (q.length() < 2) {
      return emptyPage(page, size);
    }
    int safeSize = Math.min(Math.max(size, 1), 20);
    Page<UserEntity> result =
        userRepository.searchByEmailOrDisplayNamePage(q, PageRequest.of(page, safeSize));
    List<UserSearchResult> items =
        result.getContent().stream()
            .filter(u -> !u.getId().equals(userId))
            .map(
                u -> {
                  var role = primaryRoleForUser(u.getId());
                  return new UserSearchResult(
                      u.getId(),
                      u.getEmail(),
                      u.getDisplayName(),
                      u.getAvatarUrl(),
                      role.code(),
                      role.label(),
                      role.bowlingStyle());
                })
            .toList();
    return new PageResponse<>(
        items, page, safeSize, result.getTotalElements(), result.getTotalPages());
  }

  public PageResponse<TeamMemberResponse> listMembersPaged(
      Long teamId, Long userId, String statusRaw, String query, int page, int size) {
    TeamEntity team = getActive(teamId);
    boolean captain = isCaptain(team, userId);
    if (!captain && !isActiveMember(teamId, userId)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "You must be an active team member to view the roster");
    }
    TeamMemberStatus status = parseMemberStatus(statusRaw, captain);
    String q = query == null ? "" : query.trim();
    int safeSize = Math.min(Math.max(size, 1), 20);
    Page<TeamMemberEntity> result =
        teamMemberRepository.searchByTeamIdAndStatus(
            teamId, status, q, PageRequest.of(page, safeSize));
    List<TeamMemberResponse> items =
        result.getContent().stream().map(this::toMemberResponse).toList();
    return new PageResponse<>(
        items, page, safeSize, result.getTotalElements(), result.getTotalPages());
  }

  private static TeamMemberStatus parseMemberStatus(String raw, boolean captain) {
    if (raw == null || raw.isBlank()) {
      return TeamMemberStatus.ACTIVE;
    }
    try {
      TeamMemberStatus status = TeamMemberStatus.valueOf(raw.trim().toUpperCase());
      if (status == TeamMemberStatus.PENDING && !captain) {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Captain access required");
      }
      return status;
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid member status filter");
    }
  }

  private static <T> PageResponse<T> emptyPage(int page, int size) {
    return new PageResponse<>(List.of(), page, size, 0, 1);
  }

  public List<TeamJoinRequestResponse> listPendingJoinRequests(Long captainUserId) {
    Set<Long> teamIds =
        filterMineSection(listMine(captainUserId), "owned").stream()
            .map(TeamResponse::id)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    if (teamIds.isEmpty()) {
      return List.of();
    }
    return teamMemberRepository
        .findByTeamIdInAndStatusOrderByCreatedAtDesc(teamIds, TeamMemberStatus.PENDING)
        .stream()
        .map(this::toJoinRequestResponse)
        .toList();
  }

  @Transactional
  public void rejectMember(Long teamId, Long captainUserId, Long memberUserId) {
    requireCaptain(teamId, captainUserId);
    TeamMemberEntity member =
        teamMemberRepository
            .findByTeamIdAndUserId(teamId, memberUserId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
    if (member.getStatus() != TeamMemberStatus.PENDING) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only pending requests can be declined");
    }
    if (member.getRole() == TeamMemberRole.CAPTAIN) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot decline the captain");
    }
    teamMemberRepository.delete(member);
  }

  public List<TeamMemberResponse> listMembers(Long teamId, Long userId) {
    TeamEntity team = getActive(teamId);
    boolean captain = isCaptain(team, userId);
    if (!captain && !isActiveMember(teamId, userId)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "You must be an active team member to view the roster");
    }
    return teamMemberRepository.findByTeamIdOrderByCreatedAtAsc(teamId).stream()
        .filter(m -> captain || m.getStatus() == TeamMemberStatus.ACTIVE)
        .map(this::toMemberResponse)
        .toList();
  }

  @Transactional
  public void approveMember(Long teamId, Long captainUserId, Long memberUserId) {
    requireCaptain(teamId, captainUserId);
    TeamMemberEntity member =
        teamMemberRepository
            .findByTeamIdAndUserId(teamId, memberUserId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member not found"));
    if (member.getStatus() != TeamMemberStatus.PENDING) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Member is not pending approval");
    }
    member.setStatus(TeamMemberStatus.ACTIVE);
  }

  public List<RegisteredTeamResponse> listRegisteredTeams(Long tournamentId) {
    return tournamentTeamRepository.findByTournamentId(tournamentId).stream()
        .map(
            tt -> {
              TeamEntity team = teamRepository.findById(tt.getTeamId()).orElseThrow();
              return new RegisteredTeamResponse(
                  team.getId(),
                  team.getName(),
                  team.getShortName(),
                  team.getLogoUrl(),
                  tt.getGroupName() != null ? tt.getGroupName() : "A");
            })
        .toList();
  }

  public List<TeamResponse> listRegisteredInTournament(Long tournamentId) {
    return tournamentTeamRepository.findByTournamentId(tournamentId).stream()
        .map(tt -> teamRepository.findById(tt.getTeamId()).orElseThrow())
        .map(t -> toResponse(t, null))
        .toList();
  }

  @Transactional
  public RegisteredTeamResponse assignGroup(
      Long tournamentId, Long teamId, String groupName, Long userId) {
    TournamentTeamEntity tt =
        tournamentTeamRepository
            .findByTournamentIdAndTeamId(tournamentId, teamId)
            .orElseThrow(
                () ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Team not registered in this tournament"));
    String normalized = normalizeGroup(groupName);
    int allowed =
        resolveGroupCount(
            tournamentId,
            tournamentTeamRepository.findByTournamentId(tournamentId).size());
    String[] labels = groupLabels(allowed);
    boolean valid = false;
    for (String label : labels) {
      if (label.equals(normalized)) {
        valid = true;
        break;
      }
    }
    if (!valid) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Group must be one of: " + String.join(", ", labels));
    }
    tt.setGroupName(normalized);
    tournamentTeamRepository.save(tt);
    TeamEntity team = teamRepository.findById(teamId).orElseThrow();
    return new RegisteredTeamResponse(
        team.getId(), team.getName(), team.getShortName(), team.getLogoUrl(), tt.getGroupName());
  }

  private static String normalizeGroup(String groupName) {
    if (groupName == null || groupName.isBlank()) {
      return "A";
    }
    return groupName.trim().toUpperCase();
  }

  @Transactional
  public void registerInTournament(Long tournamentId, RegisterTeamRequest request) {
    registerTeamId(tournamentId, request.teamId(), request.groupName(), true);
  }

  @Transactional
  public List<RegisteredTeamResponse> registerInTournamentBulk(
      Long tournamentId, List<Long> teamIds) {
    List<Long> unique =
        teamIds.stream().filter(Objects::nonNull).distinct().toList();
    if (unique.isEmpty()) {
      return listRegisteredTeams(tournamentId);
    }
    for (Long teamId : unique) {
      if (tournamentTeamRepository.existsByTournamentIdAndTeamId(tournamentId, teamId)) {
        continue;
      }
      registerTeamId(tournamentId, teamId, null, false);
    }
    if (isGroupFormatTournament(tournamentId)) {
      rebalanceGroups(tournamentId);
    }
    return listRegisteredTeams(tournamentId);
  }

  private void registerTeamId(
      Long tournamentId, Long teamId, String groupName, boolean rebalanceAfter) {
    if (tournamentTeamRepository.existsByTournamentIdAndTeamId(tournamentId, teamId)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Team already registered in this tournament");
    }
    getActive(teamId);
    TournamentTeamEntity tt = new TournamentTeamEntity();
    tt.setTournamentId(tournamentId);
    tt.setTeamId(teamId);
    tt.setGroupName(
        groupName != null && !groupName.isBlank()
            ? normalizeGroup(groupName)
            : autoAssignGroup(tournamentId));
    tournamentTeamRepository.save(tt);
    TournamentEntity tournament =
        tournamentRepository
            .findById(tournamentId)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
    if (tournament.getKind() != com.sportrealm.domain.TournamentKind.FRIENDLY_POOL) {
      standingsService.ensureStanding(tournamentId, teamId);
    }
    if (rebalanceAfter && isGroupFormatTournament(tournamentId)) {
      rebalanceGroups(tournamentId);
    }
  }

  /** Returns true when teams are still lumped into too few groups for a group-stage format. */
  public boolean groupsNeedRebalance(Long tournamentId) {
    List<TournamentTeamEntity> entries =
        tournamentTeamRepository.findByTournamentId(tournamentId);
    return groupsNeedRebalance(tournamentId, entries);
  }

  private boolean groupsNeedRebalance(Long tournamentId, List<TournamentTeamEntity> entries) {
    if (entries.size() < 2) {
      return false;
    }
    int target = resolveGroupCount(tournamentId, entries.size());
    if (target <= 1) {
      return false;
    }
    long distinct =
        entries.stream().map(e -> normalizeGroup(e.getGroupName())).distinct().count();
    return distinct < target;
  }

  private boolean isGroupFormatTournament(Long tournamentId) {
    return tournamentRepository
        .findById(tournamentId)
        .map(TournamentEntity::getFixturePlanJson)
        .map(String::toUpperCase)
        .map(
            json ->
                json.contains("\"FORMAT\":\"GROUP_ROUND_ROBIN\"")
                    || json.contains("\"FORMAT\":\"GROUP_THEN_KNOCKOUT\"")
                    || json.contains("\"format\":\"GROUP_ROUND_ROBIN\"")
                    || json.contains("\"format\":\"GROUP_THEN_KNOCKOUT\"")
                    || json.contains("GROUP_ROUND_ROBIN")
                    || json.contains("GROUP_THEN_KNOCKOUT"))
        .orElse(false);
  }

  /** Evenly splits registered teams across groups for group-stage formats. */
  @Transactional
  public void rebalanceGroups(Long tournamentId) {
    List<TournamentTeamEntity> entries =
        tournamentTeamRepository.findByTournamentId(tournamentId);
    if (entries.isEmpty()) {
      return;
    }
    distributeTeamsAcrossGroups(tournamentId, entries);
    tournamentTeamRepository.saveAll(entries);
    tournamentTeamRepository.flush();
  }

  @Transactional
  public void rebalanceGroupsIfNeeded(Long tournamentId) {
    if (groupsNeedRebalance(tournamentId)) {
      rebalanceGroups(tournamentId);
    }
  }

  private String autoAssignGroup(Long tournamentId) {
    List<TournamentTeamEntity> existing =
        tournamentTeamRepository.findByTournamentId(tournamentId);
    int groupCount = resolveGroupCount(tournamentId, existing.size() + 1);
    String[] groups = groupLabels(groupCount);
    Map<String, Integer> counts = new LinkedHashMap<>();
    for (String g : groups) {
      counts.put(g, 0);
    }
    for (TournamentTeamEntity entry : existing) {
      String g = normalizeGroup(entry.getGroupName());
      if (counts.containsKey(g)) {
        counts.merge(g, 1, Integer::sum);
      }
    }
    return counts.entrySet().stream()
        .min(
            Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
                .thenComparing(Map.Entry::getKey))
        .map(Map.Entry::getKey)
        .orElse("A");
  }

  private void distributeTeamsAcrossGroups(
      Long tournamentId, List<TournamentTeamEntity> entries) {
    distributeTeamsAcrossGroups(entries, resolveGroupCount(tournamentId, entries.size()));
  }

  private static void distributeTeamsAcrossGroups(
      List<TournamentTeamEntity> entries, int groupCount) {
    List<TournamentTeamEntity> shuffled = new ArrayList<>(entries);
    Collections.shuffle(shuffled, ThreadLocalRandom.current());
    int n = shuffled.size();
    groupCount = GroupCountUtils.resolveGroupCount(n, groupCount);
    String[] groups = groupLabels(groupCount);
    int base = n / groupCount;
    int remainder = n % groupCount;
    int idx = 0;
    for (int g = 0; g < groupCount; g++) {
      int size = base + (g < remainder ? 1 : 0);
      for (int j = 0; j < size; j++) {
        shuffled.get(idx++).setGroupName(groups[g]);
      }
    }
  }

  int resolveGroupCount(Long tournamentId, int teamCount) {
    return GroupCountUtils.resolveGroupCount(teamCount, readConfiguredGroupCount(tournamentId));
  }

  private int readConfiguredGroupCount(Long tournamentId) {
    return tournamentRepository
        .findById(tournamentId)
        .map(TournamentEntity::getFixturePlanJson)
        .map(this::parseGroupCount)
        .orElse(0);
  }

  private int parseGroupCount(String json) {
    if (json == null || json.isBlank()) {
      return 0;
    }
    try {
      JsonNode root = objectMapper.readTree(json);
      if (root.has("groupCount") && !root.get("groupCount").isNull()) {
        return root.get("groupCount").asInt(0);
      }
    } catch (Exception ignored) {
      // fall through
    }
    return 0;
  }

  private static String[] groupLabels(int count) {
    return java.util.Arrays.copyOf(new String[] {"A", "B", "C", "D"}, count);
  }

  @Transactional
  public void unregisterFromTournament(Long tournamentId, Long teamId) {
    TournamentEntity tournament =
        tournamentRepository
            .findById(tournamentId)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
    if (tournament.getStatus() != TournamentStatus.DRAFT) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Teams can only be removed while the tournament is in draft");
    }
    TournamentTeamEntity registration =
        tournamentTeamRepository
            .findByTournamentIdAndTeamId(tournamentId, teamId)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not in tournament"));

    for (MatchEntity match :
        matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId)) {
      if (!teamId.equals(match.getHomeTeamId()) && !teamId.equals(match.getAwayTeamId())) {
        continue;
      }
      if (match.getStatus() != MatchStatus.SCHEDULED) {
        throw new ResponseStatusException(
            HttpStatus.CONFLICT,
            "Cannot remove team — a match involving this team has already started");
      }
      matchRepository.delete(match);
    }

    tournamentSquadRepository.deleteAll(
        tournamentSquadRepository.findByTournamentIdAndTeamId(tournamentId, teamId));
    standingRepository
        .findByTournamentIdAndTeamId(tournamentId, teamId)
        .ifPresent(standingRepository::delete);
    tournamentTeamRepository.delete(registration);
    if (isGroupFormatTournament(tournamentId)) {
      rebalanceGroups(tournamentId);
    }
  }

  public TeamEntity get(Long teamId) {
    return teamRepository
        .findById(teamId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));
  }

  public TeamEntity getActive(Long teamId) {
    TeamEntity team = get(teamId);
    if (team.isDeleted()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found");
    }
    return team;
  }

  public TeamResponse getPublicSummary(Long teamId, Long userId) {
    return toResponse(getActive(teamId), userId);
  }

  public TeamPublicProfileResponse getPublicProfile(Long teamId) {
    TeamEntity team = getActive(teamId);
    long memberCount =
        teamMemberRepository.countByTeamIdAndStatus(team.getId(), TeamMemberStatus.ACTIVE);
    List<TeamPublicMemberRow> members =
        teamMemberRepository
            .findByTeamIdAndStatusOrderByCreatedAtAsc(team.getId(), TeamMemberStatus.ACTIVE)
            .stream()
            .map(this::toPublicMemberRow)
            .toList();
    return new TeamPublicProfileResponse(
        team.getId(),
        team.getName(),
        team.getShortName(),
        team.getLogoUrl(),
        memberCount,
        members);
  }

  private TeamPublicMemberRow toPublicMemberRow(TeamMemberEntity member) {
    UserEntity user = userRepository.findById(member.getUserId()).orElseThrow();
    var role = primaryRoleForUser(user.getId());
    Long playerId =
        playerRepository
            .findByUserIdAndOrgIdIsNull(user.getId())
            .map(PlayerEntity::getId)
            .orElse(null);
    return new TeamPublicMemberRow(
        playerId,
        user.getDisplayName(),
        user.getAvatarUrl(),
        role.label(),
        member.getRole().name());
  }

  @Transactional
  public TeamResponse updateTeam(Long teamId, Long userId, UpdateTeamRequest request) {
    requireCaptain(teamId, userId);
    TeamEntity team = getActive(teamId);
    if (request.name() != null && !request.name().isBlank()) {
      String name = request.name().trim();
      teamRepository
          .findByNameIgnoreCaseAndDeletedAtIsNull(name)
          .ifPresent(
              existing -> {
                if (!existing.getId().equals(teamId)) {
                  throw new ResponseStatusException(HttpStatus.CONFLICT, "Team name already taken");
                }
              });
      team.setName(name);
      if (request.shortName() == null || request.shortName().isBlank()) {
        team.setShortName(deriveShortName(name, null));
      }
    }
    if (request.shortName() != null && !request.shortName().isBlank()) {
      team.setShortName(request.shortName().trim().toUpperCase());
    }
    if (request.logoUrl() != null) {
      team.setLogoUrl(request.logoUrl().isBlank() ? null : request.logoUrl().trim());
    }
    teamRepository.save(team);
    return toResponse(team, userId);
  }

  @Transactional
  public void deleteTeam(Long teamId, Long userId) {
    requireCaptain(teamId, userId);
    TeamEntity team = getActive(teamId);
    for (TournamentTeamEntity registration : tournamentTeamRepository.findByTeamId(teamId)) {
      TournamentEntity tournament =
          tournamentRepository
              .findById(registration.getTournamentId())
              .orElseThrow(
                  () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
      if (tournament.getStatus() == TournamentStatus.DRAFT) {
        unregisterFromTournament(tournament.getId(), teamId);
      }
    }
    team.setDeletedAt(Instant.now());
    teamRepository.save(team);
  }

  /** @deprecated use {@link #updateTeam} */
  @Transactional
  public TeamResponse updateLogo(Long teamId, Long userId, UpdateTeamRequest request) {
    return updateTeam(teamId, userId, request);
  }

  private static String deriveShortName(String name, String provided) {
    if (provided != null && !provided.isBlank()) {
      return provided.trim().toUpperCase();
    }
    String[] parts = name.trim().split("\\s+");
    if (parts.length >= 2) {
      return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }
    String trimmed = name.trim();
    return trimmed.length() <= 3 ? trimmed.toUpperCase() : trimmed.substring(0, 2).toUpperCase();
  }

  private void requireCaptain(Long teamId, Long userId) {
    TeamEntity team = getActive(teamId);
    if (!isCaptain(team, userId)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Captain access required");
    }
  }

  private boolean isCaptain(TeamEntity team, Long userId) {
    if (userId == null) {
      return false;
    }
    if (team.getCreatedByUserId().equals(userId)) {
      return true;
    }
    return teamMemberRepository
        .findByTeamIdAndUserId(team.getId(), userId)
        .filter(
            m ->
                m.getRole() == TeamMemberRole.CAPTAIN
                    && m.getStatus() == TeamMemberStatus.ACTIVE)
        .isPresent();
  }

  private boolean isActiveMember(Long teamId, Long userId) {
    return teamMemberRepository
        .findByTeamIdAndUserId(teamId, userId)
        .filter(m -> m.getStatus() == TeamMemberStatus.ACTIVE)
        .isPresent();
  }

  private TeamJoinPolicy parseJoinPolicy(String raw) {
    if (raw == null || raw.isBlank()) {
      return TeamJoinPolicy.APPROVAL;
    }
    try {
      return TeamJoinPolicy.valueOf(raw.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid join policy");
    }
  }

  private TeamMemberResponse toMemberResponse(TeamMemberEntity member) {
    UserEntity user = userRepository.findById(member.getUserId()).orElseThrow();
    var role = primaryRoleForUser(user.getId());
    Long playerId =
        playerRepository
            .findByUserIdAndOrgIdIsNull(user.getId())
            .map(PlayerEntity::getId)
            .orElse(null);
    return new TeamMemberResponse(
        user.getId(),
        playerId,
        user.getDisplayName(),
        user.getEmail(),
        user.getAvatarUrl(),
        member.getStatus().name(),
        member.getRole().name(),
        role.code(),
        role.label(),
        role.bowlingStyle(),
        member.getCreatedAt());
  }

  private TeamJoinRequestResponse toJoinRequestResponse(TeamMemberEntity member) {
    TeamEntity team = get(member.getTeamId());
    UserEntity user = userRepository.findById(member.getUserId()).orElseThrow();
    var role = primaryRoleForUser(user.getId());
    return new TeamJoinRequestResponse(
        team.getId(),
        team.getName(),
        team.getShortName(),
        team.getLogoUrl(),
        user.getId(),
        user.getDisplayName(),
        user.getEmail(),
        user.getAvatarUrl(),
        role.code(),
        role.label(),
        role.bowlingStyle(),
        member.getCreatedAt());
  }

  private record UserPrimaryRole(String code, String label, String bowlingStyle) {}

  private UserPrimaryRole primaryRoleForUser(Long userId) {
    return playerRepository
        .findByUserIdAndOrgIdIsNull(userId)
        .map(
            player -> {
              String code = player.getPrimaryRole();
              if (code == null || code.isBlank()) {
                return new UserPrimaryRole(null, null, null);
              }
              return new UserPrimaryRole(
                  code,
                  playerRoleService.labelFor(PlayerRoleService.PRIMARY_ROLE, code),
                  player.getBowlingStyle());
            })
        .orElse(new UserPrimaryRole(null, null, null));
  }

  public TeamResponse toResponse(TeamEntity team, Long viewerUserId) {
    long memberCount = teamMemberRepository.countByTeamIdAndStatus(team.getId(), TeamMemberStatus.ACTIVE);
    String myStatus = null;
    boolean isCaptain = false;
    if (viewerUserId != null) {
      isCaptain = isCaptain(team, viewerUserId);
      var membership = teamMemberRepository.findByTeamIdAndUserId(team.getId(), viewerUserId);
      if (membership.isPresent()) {
        myStatus = membership.get().getStatus().name();
      }
    }
    return new TeamResponse(
        team.getId(),
        team.getOrgId(),
        team.getName(),
        team.getShortName(),
        team.getCreatedByUserId(),
        team.getJoinPolicy().name(),
        memberCount,
        myStatus,
        isCaptain,
        team.getLogoUrl());
  }
}
