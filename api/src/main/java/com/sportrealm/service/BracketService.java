package com.sportrealm.service;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentTeamEntity;
import com.sportrealm.dto.FixturePlanDto;
import com.sportrealm.dto.StandingRow;
import com.sportrealm.repository.MatchEventRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Builds knockout brackets and advances winners into later rounds. */
@Service
public class BracketService {

  public static final String SLOT_HOME = "HOME";
  public static final String SLOT_AWAY = "AWAY";

  private final MatchRepository matchRepository;
  private final MatchEventRepository eventRepository;
  private final TournamentTeamRepository tournamentTeamRepository;
  private final TeamRepository teamRepository;
  private final TournamentService tournamentService;
  private final OrganizationService organizationService;
  private final StandingsService standingsService;
  private final NotificationService notificationService;

  public BracketService(
      MatchRepository matchRepository,
      MatchEventRepository eventRepository,
      TournamentTeamRepository tournamentTeamRepository,
      TeamRepository teamRepository,
      TournamentService tournamentService,
      OrganizationService organizationService,
      StandingsService standingsService,
      NotificationService notificationService) {
    this.matchRepository = matchRepository;
    this.eventRepository = eventRepository;
    this.tournamentTeamRepository = tournamentTeamRepository;
    this.teamRepository = teamRepository;
    this.tournamentService = tournamentService;
    this.organizationService = organizationService;
    this.standingsService = standingsService;
    this.notificationService = notificationService;
  }

  @Transactional
  public List<MatchEntity> generateKnockoutBracket(
      Long tournamentId, Long userId, List<Long> seededTeamIds) {
    TournamentEntity tournament = tournamentService.get(tournamentId);
    organizationService.requireAdmin(tournament.getOrgId(), userId);
    if (seededTeamIds.size() < 2) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Need at least 2 teams");
    }
    int bracketSize = nextPowerOfTwo(seededTeamIds.size());
    List<Long> seeded = new ArrayList<>(seededTeamIds);
    while (seeded.size() < bracketSize) {
      seeded.add(null);
    }

    int rounds = (int) (Math.log(bracketSize) / Math.log(2));
    List<List<MatchEntity>> roundMatches = new ArrayList<>();
    int matchNum = nextMatchNumber(tournamentId);

    for (int r = 0; r < rounds; r++) {
      int matchesInRound = bracketSize / (1 << (r + 1));
      String roundLabel = roundLabelForRoundIndex(rounds, r);
      List<MatchEntity> layer = new ArrayList<>();
      for (int m = 0; m < matchesInRound; m++) {
        MatchEntity match = new MatchEntity();
        match.setTournamentId(tournamentId);
        match.setRound(roundLabel);
        match.setMatchNumber(matchNum++);
        match.setStatus(MatchStatus.SCHEDULED);
        layer.add(matchRepository.save(match));
      }
      roundMatches.add(layer);
    }

    for (int r = 0; r < rounds - 1; r++) {
      List<MatchEntity> current = roundMatches.get(r);
      List<MatchEntity> next = roundMatches.get(r + 1);
      for (int i = 0; i < current.size(); i++) {
        MatchEntity feeder = current.get(i);
        MatchEntity target = next.get(i / 2);
        feeder.setNextMatchId(target.getId());
        feeder.setNextMatchSlot(i % 2 == 0 ? SLOT_HOME : SLOT_AWAY);
        matchRepository.save(feeder);
      }
    }

    List<MatchEntity> firstRound = roundMatches.get(0);
    for (int i = 0; i < firstRound.size(); i++) {
      MatchEntity m = firstRound.get(i);
      Long home = seeded.get(i * 2);
      Long away = seeded.get(i * 2 + 1);
      m.setHomeTeamId(home);
      m.setAwayTeamId(away);
      if (home != null && away == null) {
        autoAdvanceBye(m, home);
      } else if (away != null && home == null) {
        autoAdvanceBye(m, away);
      }
      matchRepository.save(m);
    }

    return flatten(roundMatches);
  }

  @Transactional
  public List<MatchEntity> generatePlayoffsFromGroups(Long tournamentId, Long userId) {
    TournamentEntity tournament = tournamentService.get(tournamentId);
    organizationService.requireAdmin(tournament.getOrgId(), userId);
    FixturePlanDto plan = readPlan(tournament);
    int advance = Math.max(1, plan.getAdvancePerGroup());

    List<Long> qualifiers = new ArrayList<>();
    for (var group : standingsService.getGroupedStandings(tournamentId)) {
      if ("Overall".equals(group.groupName())) {
        continue;
      }
      int groupSize = group.standings().size();
      if (groupSize > 0 && advance > groupSize) {
        throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "Cannot advance "
                + advance
                + " teams from group "
                + group.groupName()
                + " (only "
                + groupSize
                + " team"
                + (groupSize == 1 ? "" : "s")
                + " in group)");
      }
      group.standings().stream()
          .sorted(Comparator.comparingInt(StandingRow::position))
          .limit(advance)
          .map(StandingRow::teamId)
          .forEach(qualifiers::add);
    }
    if (qualifiers.size() < 2) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Need at least 2 qualified teams. Finish group matches or adjust advance per group.");
    }
    List<MatchEntity> existing =
        matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId);
    boolean hasKnockout =
        existing.stream().anyMatch(m -> isKnockoutRound(m.getRound()));
    if (hasKnockout) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Playoff bracket already exists for this tournament");
    }
    return generateKnockoutBracket(tournamentId, userId, qualifiers);
  }

  @Transactional
  public void advanceWinnerIfBracket(MatchEntity completed) {
    if (completed.getWinnerTeamId() == null || completed.getNextMatchId() == null) {
      return;
    }
    MatchEntity next =
        matchRepository
            .findById(completed.getNextMatchId())
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Next match not found"));
    if (SLOT_AWAY.equalsIgnoreCase(completed.getNextMatchSlot())) {
      next.setAwayTeamId(completed.getWinnerTeamId());
    } else {
      next.setHomeTeamId(completed.getWinnerTeamId());
    }
    matchRepository.save(next);

    String winnerName =
        teamRepository
            .findById(completed.getWinnerTeamId())
            .map(t -> t.getName())
            .orElse("Team");
    notificationService.notifyKnockoutAdvanced(next, winnerName, completed.getRound());
  }

  @Transactional
  public void revertAdvancementIfAllowed(MatchEntity completed) {
    revertAdvancement(completed, false);
  }

  @Transactional
  public void revertAdvancement(MatchEntity completed, boolean force) {
    if (completed.getNextMatchId() == null || completed.getWinnerTeamId() == null) {
      return;
    }
    MatchEntity next =
        matchRepository
            .findById(completed.getNextMatchId())
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Next match not found"));
    if (!force) {
      if (next.getStatus() != MatchStatus.SCHEDULED
          || !eventRepository.findByMatchIdOrderBySequenceNumAsc(next.getId()).isEmpty()) {
        throw new ResponseStatusException(
            HttpStatus.CONFLICT,
            "Cannot void result: the next knockout match has already started");
      }
    } else if (next.getFinalizedAt() != null) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT,
          "Cannot force void: the next knockout match result is already confirmed");
    }
    if (SLOT_AWAY.equalsIgnoreCase(completed.getNextMatchSlot())) {
      if (!completed.getWinnerTeamId().equals(next.getAwayTeamId())) {
        return;
      }
      next.setAwayTeamId(null);
    } else {
      if (!completed.getWinnerTeamId().equals(next.getHomeTeamId())) {
        return;
      }
      next.setHomeTeamId(null);
    }
    matchRepository.save(next);
  }

  private void autoAdvanceBye(MatchEntity byeMatch, Long teamId) {
    byeMatch.setWinnerTeamId(teamId);
    byeMatch.setStatus(MatchStatus.COMPLETED);
    byeMatch.setFinalizedAt(java.time.Instant.now());
    byeMatch.setResultType("BYE");
    matchRepository.save(byeMatch);
    advanceWinnerIfBracket(byeMatch);
  }

  public static boolean isKnockoutRound(String round) {
    if (round == null) {
      return false;
    }
    String r = round.toLowerCase();
    return r.contains("final")
        || r.contains("semi")
        || r.contains("quarter")
        || r.contains("round of")
        || r.contains("playoff")
        || r.contains("knockout");
  }

  public static boolean isLeagueOrGroupStage(MatchEntity match) {
    if (match.getRound() == null) {
      return true;
    }
    if (isKnockoutRound(match.getRound())) {
      return false;
    }
    return "League".equalsIgnoreCase(match.getRound())
        || match.getRound().startsWith("Group")
        || match.getGroupName() != null;
  }

  private static int nextPowerOfTwo(int n) {
    int p = 1;
    while (p < n) {
      p <<= 1;
    }
    return p;
  }

  private static String roundLabelForRoundIndex(int totalRounds, int roundIndex) {
    int remaining = totalRounds - roundIndex;
    return switch (remaining) {
      case 1 -> "Final";
      case 2 -> "Semi-final";
      case 3 -> "Quarter-final";
      default -> "Round of " + (1 << remaining);
    };
  }

  private int nextMatchNumber(Long tournamentId) {
    return matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId).stream()
            .mapToInt(MatchEntity::getMatchNumber)
            .max()
            .orElse(0)
        + 1;
  }

  private static List<MatchEntity> flatten(List<List<MatchEntity>> rounds) {
    List<MatchEntity> all = new ArrayList<>();
    for (List<MatchEntity> layer : rounds) {
      all.addAll(layer);
    }
    return all;
  }

  private FixturePlanDto readPlan(TournamentEntity tournament) {
    FixturePlanDto plan = new FixturePlanDto();
    if (tournament.getFixturePlanJson() != null && !tournament.getFixturePlanJson().isBlank()) {
      try {
        plan =
            new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(tournament.getFixturePlanJson(), FixturePlanDto.class);
      } catch (Exception ignored) {
        // defaults
      }
    }
    return plan;
  }

  /** Seed team ids from tournament registration order. */
  public List<Long> registeredTeamIds(Long tournamentId) {
    return tournamentTeamRepository.findByTournamentId(tournamentId).stream()
        .map(TournamentTeamEntity::getTeamId)
        .toList();
  }
}
