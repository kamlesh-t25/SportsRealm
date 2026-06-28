package com.sportrealm.service;

import com.sportrealm.domain.BallType;
import com.sportrealm.domain.SportEntity;
import com.sportrealm.domain.TournamentKind;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.domain.TeamMemberStatus;
import com.sportrealm.domain.TournamentTeamEntity;
import com.sportrealm.dto.CreateTournamentRequest;
import com.sportrealm.dto.PublishChecklistItem;
import com.sportrealm.dto.PublishChecklistResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.dto.FixturePlanDto;
import com.sportrealm.dto.UpdateTournamentRequest;
import com.sportrealm.dto.TournamentResponse;
import com.sportrealm.repository.MatchOfficialRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.SportRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.TeamMemberRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import com.sportrealm.util.SlugUtils;
import com.sportrealm.util.TournamentDateUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TournamentService {

  private final TournamentRepository tournamentRepository;
  private final SportRepository sportRepository;
  private final TournamentTeamRepository tournamentTeamRepository;
  private final OrganizationService organizationService;
  private final StandingsService standingsService;
  private final MatchRepository matchRepository;
  private final MatchOfficialRepository matchOfficialRepository;
  private final TeamMemberRepository teamMemberRepository;
  private final ObjectMapper objectMapper;

  public TournamentService(
      TournamentRepository tournamentRepository,
      SportRepository sportRepository,
      TournamentTeamRepository tournamentTeamRepository,
      OrganizationService organizationService,
      StandingsService standingsService,
      MatchRepository matchRepository,
      MatchOfficialRepository matchOfficialRepository,
      TeamMemberRepository teamMemberRepository,
      ObjectMapper objectMapper) {
    this.tournamentRepository = tournamentRepository;
    this.sportRepository = sportRepository;
    this.tournamentTeamRepository = tournamentTeamRepository;
    this.organizationService = organizationService;
    this.standingsService = standingsService;
    this.matchRepository = matchRepository;
    this.matchOfficialRepository = matchOfficialRepository;
    this.teamMemberRepository = teamMemberRepository;
    this.objectMapper = objectMapper;
  }

  @Transactional
  public TournamentResponse create(Long orgId, Long userId, CreateTournamentRequest request) {
    organizationService.requireAdmin(orgId, userId);
    SportEntity cricket =
        sportRepository
            .findByKeyName("cricket")
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR));

    String orgSlug = organizationService.getOrg(orgId).getSlug();
    String slug =
        SlugUtils.uniqueTournamentSlug(
            orgSlug,
            request.name(),
            candidate ->
                tournamentRepository.findByOrgIdAndSlug(orgId, candidate).isPresent()
                    || tournamentRepository.findBySlug(candidate).isPresent());

    TournamentDateUtils.validateRequired(request.startDate(), request.endDate());

    TournamentEntity t = new TournamentEntity();
    t.setOrgId(orgId);
    t.setSportId(cricket.getId());
    t.setName(request.name().trim());
    t.setSlug(slug);
    t.setOversPerInnings(request.oversPerInnings() > 0 ? request.oversPerInnings() : 20);
    t.setSuperOverOnTie(request.superOverOnTie() == null || request.superOverOnTie());
    t.setVenue(request.venue());
    t.setStartDate(request.startDate());
    t.setEndDate(request.endDate());
    t.setStatus(TournamentStatus.DRAFT);
    t.setBallType(request.ballType() != null ? request.ballType() : BallType.LEATHER);
    tournamentRepository.save(t);
    return toResponse(t);
  }

  @Transactional
  public TournamentResponse publish(Long tournamentId, Long userId) {
    TournamentEntity t = get(tournamentId);
    organizationService.requireAdmin(t.getOrgId(), userId);
    if (t.getKind() == TournamentKind.FRIENDLY_POOL) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot publish the friendly match pool");
    }
    PublishChecklistResponse checklist = publishChecklist(tournamentId, userId);
    if (!checklist.readyToPublish()) {
      List<String> missing = new ArrayList<>();
      long teamCount =
          tournamentTeamRepository.findByTournamentId(tournamentId).size();
      long matchCount =
          matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId).size();
      if (teamCount < 2) {
        missing.add("register at least 2 teams (currently " + teamCount + ")");
      }
      if (matchCount == 0) {
        missing.add("generate fixtures (no matches yet)");
      }
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Cannot publish yet: " + String.join("; ", missing) + ".");
    }
    t.setStatus(TournamentStatus.UPCOMING);
    tournamentRepository.save(t);
    initStandings(t);
    return toResponse(t);
  }

  @Transactional
  public TournamentResponse update(Long tournamentId, Long userId, UpdateTournamentRequest request) {
    TournamentEntity t = get(tournamentId);
    organizationService.requireAdmin(t.getOrgId(), userId);
    if (request.name() != null && !request.name().isBlank()) {
      t.setName(request.name().trim());
    }
    if (request.venue() != null) {
      t.setVenue(request.venue().isBlank() ? null : request.venue().trim());
    }
    if (request.startDate() != null) {
      t.setStartDate(request.startDate());
    }
    if (request.endDate() != null) {
      t.setEndDate(request.endDate());
    }
    TournamentDateUtils.validate(t.getStartDate(), t.getEndDate());
    if (request.oversPerInnings() != null && request.oversPerInnings() > 0) {
      t.setOversPerInnings(request.oversPerInnings());
    }
    if (request.superOverOnTie() != null) {
      t.setSuperOverOnTie(request.superOverOnTie());
    }
    if (request.ballType() != null) {
      t.setBallType(request.ballType());
    }
    tournamentRepository.save(t);
    return toResponse(t);
  }

  private void initStandings(TournamentEntity t) {
    for (TournamentTeamEntity tt : tournamentTeamRepository.findByTournamentId(t.getId())) {
      standingsService.ensureStanding(t.getId(), tt.getTeamId());
    }
  }

  public List<TournamentResponse> listByOrg(Long orgId, Long userId) {
    organizationService.requireMember(orgId, userId);
    return tournamentRepository.findByOrgIdOrderByCreatedAtDesc(orgId).stream()
        .filter(t -> t.getKind() != TournamentKind.FRIENDLY_POOL)
        .map(this::toResponse)
        .toList();
  }

  public TournamentEntity get(Long id) {
    return tournamentRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
  }

  public TournamentResponse getResponse(Long id, Long userId) {
    TournamentEntity t = get(id);
    organizationService.requireMember(t.getOrgId(), userId);
    return toResponse(t);
  }

  public TournamentEntity getBySlug(String slug) {
    return tournamentRepository
        .findBySlug(slug)
        .filter(t -> t.getStatus() != TournamentStatus.DRAFT)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
  }

  /** Published tournaments are public; draft tournaments visible to org members/admins. */
  public TournamentEntity resolvePublicTournament(String slug, Long userId) {
    TournamentEntity t =
        tournamentRepository
            .findBySlug(slug)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
    if (t.getStatus() != TournamentStatus.DRAFT) {
      return t;
    }
    if (userId != null && organizationService.canAccessOrg(t.getOrgId(), userId)) {
      return t;
    }
    throw new ResponseStatusException(
        HttpStatus.FORBIDDEN, "This tournament is not published yet.");
  }

  public List<TournamentEntity> listPublic(String query) {
    String q = query.toLowerCase();
    return tournamentRepository.findByStatusNotOrderByCreatedAtDesc(TournamentStatus.DRAFT).stream()
        .filter(t -> t.getName().toLowerCase().contains(q) || (t.getSlug() != null && t.getSlug().contains(q)))
        .toList();
  }

  public List<TournamentEntity> listAllPublic() {
    return tournamentRepository.findByStatusNotOrderByCreatedAtDesc(TournamentStatus.DRAFT).stream()
        .filter(t -> t.getKind() != TournamentKind.FRIENDLY_POOL)
        .sorted(Comparator.comparing(TournamentEntity::getName, String.CASE_INSENSITIVE_ORDER))
        .toList();
  }

  public TournamentResponse toResponse(TournamentEntity t) {
    return new TournamentResponse(
        t.getId(),
        t.getOrgId(),
        t.getName(),
        t.getSlug(),
        t.getStatus(),
        t.getKind(),
        t.getBallType(),
        t.getOversPerInnings(),
        t.getTiePoints(),
        t.isSuperOverOnTie(),
        t.getVenue(),
        t.getStartDate(),
        t.getEndDate(),
        readFixturePlan(t));
  }

  private FixturePlanDto readFixturePlan(TournamentEntity t) {
    if (t.getFixturePlanJson() == null || t.getFixturePlanJson().isBlank()) {
      FixturePlanDto plan = new FixturePlanDto();
      if (t.getVenue() != null && !t.getVenue().isBlank()) {
        plan.getVenues().add(t.getVenue());
      }
      return plan;
    }
    try {
      return objectMapper.readValue(t.getFixturePlanJson(), FixturePlanDto.class);
    } catch (JsonProcessingException e) {
      return new FixturePlanDto();
    }
  }

  public PublishChecklistResponse publishChecklist(Long tournamentId, Long userId) {
    TournamentEntity t = get(tournamentId);
    organizationService.requireAdmin(t.getOrgId(), userId);
    List<TournamentTeamEntity> teams = tournamentTeamRepository.findByTournamentId(tournamentId);
    List<com.sportrealm.domain.MatchEntity> matches =
        matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId);

    boolean hasTeams = teams.size() >= 2;
    boolean rostersReady =
        !teams.isEmpty()
            && teams.stream()
                .allMatch(
                    tt ->
                        teamMemberRepository.countByTeamIdAndStatus(
                                tt.getTeamId(), TeamMemberStatus.ACTIVE)
                            >= 2);
    boolean fixturesGenerated = !matches.isEmpty();
    boolean scorersAssigned =
        !matches.isEmpty()
            && matches.stream()
                .allMatch(m -> !matchOfficialRepository.findByMatchId(m.getId()).isEmpty());
    boolean published = t.getStatus() != TournamentStatus.DRAFT;

    List<PublishChecklistItem> items = new ArrayList<>();
    items.add(
        new PublishChecklistItem(
            "teams",
            "At least 2 teams registered",
            hasTeams,
            teams.size() + " team(s) registered — search existing teams on the Teams tab",
            "/admin/tournament/" + tournamentId,
            true));
    items.add(
        new PublishChecklistItem(
            "fixtures",
            "Fixtures generated",
            fixturesGenerated,
            fixturesGenerated ? matches.size() + " matches" : "Generate fixtures on the Fixtures tab",
            "/admin/tournament/" + tournamentId,
            true));
    items.add(
        new PublishChecklistItem(
            "rosters",
            "Team rosters ready (≥2 members per team)",
            rostersReady,
            rostersReady
                ? "All registered teams have enough players"
                : "Captains add members on My teams — not managed here",
            "/teams",
            false));
    items.add(
        new PublishChecklistItem(
            "scorers",
            "Scorers assigned to matches",
            scorersAssigned,
            scorersAssigned ? "All matches have a scorer" : "Assign scorers from the Matches tab",
            "/admin/tournament/" + tournamentId,
            false));
    items.add(
        new PublishChecklistItem(
            "published",
            "Tournament published",
            published,
            published
                ? "Visible at /tournaments and in public match listings"
                : "Draft tournaments are hidden from fans until you publish",
            "/admin/tournament/" + tournamentId,
            false));

    long done = items.stream().filter(PublishChecklistItem::done).count();
    boolean ready = hasTeams && fixturesGenerated;
    return new PublishChecklistResponse(
        items, ready, (int) done, items.size());
  }
}
