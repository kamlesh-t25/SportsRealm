package com.sportrealm.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.PlayerTournamentStatsEntity;
import com.sportrealm.domain.TournamentStandingEntity;
import com.sportrealm.dto.GroupStandingsResponse;
import com.sportrealm.dto.LeaderboardRow;
import com.sportrealm.dto.StandingRow;
import com.sportrealm.domain.TournamentTeamEntity;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.PlayerTournamentStatsRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.TournamentStandingRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import com.sportrealm.sport.cricket.CricketMatchState;
import com.sportrealm.util.MvpPointsCalculator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StandingsService {

  private final TournamentStandingRepository standingRepository;
  private final PlayerTournamentStatsRepository statsRepository;
  private final PlayerRepository playerRepository;
  private final TeamRepository teamRepository;
  private final PlayerService playerService;
  private final TournamentTeamRepository tournamentTeamRepository;
  private final TournamentRepository tournamentRepository;
  private final MatchRepository matchRepository;

  public StandingsService(
      TournamentStandingRepository standingRepository,
      PlayerTournamentStatsRepository statsRepository,
      PlayerRepository playerRepository,
      TeamRepository teamRepository,
      PlayerService playerService,
      TournamentTeamRepository tournamentTeamRepository,
      TournamentRepository tournamentRepository,
      MatchRepository matchRepository) {
    this.standingRepository = standingRepository;
    this.statsRepository = statsRepository;
    this.playerRepository = playerRepository;
    this.teamRepository = teamRepository;
    this.playerService = playerService;
    this.tournamentTeamRepository = tournamentTeamRepository;
    this.tournamentRepository = tournamentRepository;
    this.matchRepository = matchRepository;
  }

  @Transactional
  public void ensureStanding(Long tournamentId, Long teamId) {
    standingRepository
        .findByTournamentIdAndTeamId(tournamentId, teamId)
        .orElseGet(
            () -> {
              TournamentStandingEntity s = new TournamentStandingEntity();
              s.setTournamentId(tournamentId);
              s.setTeamId(teamId);
              return standingRepository.save(s);
            });
  }

  @Transactional
  public void updateAfterMatch(MatchEntity match, CricketMatchState state) {
    if (!BracketService.isLeagueOrGroupStage(match)) {
      return;
    }
    Long tournamentId = match.getTournamentId();
    ensureStanding(tournamentId, match.getHomeTeamId());
    ensureStanding(tournamentId, match.getAwayTeamId());

    TournamentStandingEntity home = standingRepository.findByTournamentIdAndTeamId(tournamentId, match.getHomeTeamId()).orElseThrow();
    TournamentStandingEntity away = standingRepository.findByTournamentIdAndTeamId(tournamentId, match.getAwayTeamId()).orElseThrow();

    int winPts = resolveWinPoints(tournamentId);
    int tiePts = resolveTiePoints(tournamentId);

    home.setPlayed(home.getPlayed() + 1);
    away.setPlayed(away.getPlayed() + 1);

    Long winner = state.getWinnerTeamId();
    if ("TIE".equals(state.getResultType())) {
      home.setTied(home.getTied() + 1);
      away.setTied(away.getTied() + 1);
      home.setPoints(home.getPoints() + tiePts);
      away.setPoints(away.getPoints() + tiePts);
    } else if (winner != null) {
      TournamentStandingEntity winStanding = winner.equals(home.getTeamId()) ? home : away;
      TournamentStandingEntity loseStanding = winner.equals(home.getTeamId()) ? away : home;
      winStanding.setWon(winStanding.getWon() + 1);
      winStanding.setPoints(winStanding.getPoints() + winPts);
      loseStanding.setLost(loseStanding.getLost() + 1);
    }

    applyInningsNrr(match, state);

    standingRepository.save(home);
    standingRepository.save(away);

    for (CricketMatchState.PlayerInningsStats ps : state.getPlayerStats().values()) {
      PlayerTournamentStatsEntity stats =
          statsRepository
              .findByTournamentIdAndPlayerId(tournamentId, ps.getPlayerId())
              .orElseGet(
                  () -> {
                    PlayerTournamentStatsEntity s = new PlayerTournamentStatsEntity();
                    s.setTournamentId(tournamentId);
                    s.setPlayerId(ps.getPlayerId());
                    return s;
                  });
      stats.setRuns(stats.getRuns() + ps.getRuns());
      stats.setBallsFaced(stats.getBallsFaced() + ps.getBalls());
      stats.setFours(stats.getFours() + ps.getFours());
      stats.setSixes(stats.getSixes() + ps.getSixes());
      stats.setWickets(stats.getWickets() + ps.getWickets());
      stats.setBallsBowled(stats.getBallsBowled() + ps.getBallsBowled());
      stats.setRunsConceded(stats.getRunsConceded() + ps.getRunsConceded());
      if (ps.isOut() && !ps.isRetiredHurt()) {
        stats.setDismissals(stats.getDismissals() + 1);
      }
      if (ps.getRuns() > stats.getHighestScore()) {
        stats.setHighestScore(ps.getRuns());
      }
      statsRepository.save(stats);
    }

    applyFieldingCredits(tournamentId, state);

    playerService.updateCareerStatsAfterMatch(match, state);
  }

  private void applyFieldingCredits(Long tournamentId, CricketMatchState state) {
    for (CricketMatchState.PlayerInningsStats ps : state.getPlayerStats().values()) {
      if (!ps.isOut() || ps.isRetiredHurt()) {
        continue;
      }
      String wicketType = ps.getWicketType();
      if (wicketType == null) {
        continue;
      }
      Long resolvedFielderId = ps.getDismissalFielderId();
      if (resolvedFielderId == null && !"CAUGHT_BOWLED".equals(wicketType)) {
        continue;
      }
      if ("CAUGHT_BOWLED".equals(wicketType) && ps.getDismissalBowlerId() != null) {
        resolvedFielderId = ps.getDismissalBowlerId();
      }
      if (resolvedFielderId == null) {
        continue;
      }
      final Long fielderId = resolvedFielderId;

      PlayerTournamentStatsEntity fielderStats =
          statsRepository
              .findByTournamentIdAndPlayerId(tournamentId, fielderId)
              .orElseGet(
                  () -> {
                    PlayerTournamentStatsEntity s = new PlayerTournamentStatsEntity();
                    s.setTournamentId(tournamentId);
                    s.setPlayerId(fielderId);
                    return s;
                  });

      switch (wicketType) {
        case "CAUGHT", "CAUGHT_BOWLED" -> fielderStats.setCatches(fielderStats.getCatches() + 1);
        case "STUMPED" -> fielderStats.setStumpings(fielderStats.getStumpings() + 1);
        case "RUN_OUT" -> fielderStats.setRunOuts(fielderStats.getRunOuts() + 1);
        default -> {
          continue;
        }
      }
      statsRepository.save(fielderStats);
    }
  }

  private void applyInningsNrr(MatchEntity match, CricketMatchState state) {
    Long batFirst = state.getInnings1BattingTeamId();
    if (batFirst == null) {
      return;
    }
    Long batSecond =
        batFirst.equals(match.getHomeTeamId()) ? match.getAwayTeamId() : match.getHomeTeamId();

    int firstRuns = state.getInnings1Runs();
    int firstBalls = state.getInnings1Overs() * 6 + state.getInnings1Balls();
    int secondRuns = state.getRuns();
    int secondBalls = state.getOvers() * 6 + state.getBalls();

    TournamentStandingEntity first =
        standingRepository
            .findByTournamentIdAndTeamId(match.getTournamentId(), batFirst)
            .orElseThrow();
    TournamentStandingEntity second =
        standingRepository
            .findByTournamentIdAndTeamId(match.getTournamentId(), batSecond)
            .orElseThrow();

    addRuns(first, firstRuns, firstBalls, secondRuns, secondBalls);
    addRuns(second, secondRuns, secondBalls, firstRuns, firstBalls);
    first.setNrr(calculateNrr(first));
    second.setNrr(calculateNrr(second));
    standingRepository.save(first);
    standingRepository.save(second);
  }

  private void addRuns(
      TournamentStandingEntity s,
      int scored,
      int ballsFaced,
      int conceded,
      int ballsBowled) {
    s.setRunsScored(s.getRunsScored() + scored);
    s.setRunsConceded(s.getRunsConceded() + conceded);
    s.setBallsFaced(s.getBallsFaced() + ballsFaced);
    s.setBallsBowled(s.getBallsBowled() + ballsBowled);
  }

  public static BigDecimal calculateNrr(TournamentStandingEntity s) {
    if (s.getBallsFaced() == 0 || s.getBallsBowled() == 0) {
      return BigDecimal.ZERO;
    }
    BigDecimal runRate =
        BigDecimal.valueOf(s.getRunsScored())
            .divide(BigDecimal.valueOf(s.getBallsFaced()), 6, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(6));
    BigDecimal concededRate =
        BigDecimal.valueOf(s.getRunsConceded())
            .divide(BigDecimal.valueOf(s.getBallsBowled()), 6, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(6));
    return runRate.subtract(concededRate).setScale(3, RoundingMode.HALF_UP);
  }

  public List<StandingRow> getStandings(Long tournamentId) {
    return getStandings(tournamentId, null);
  }

  public List<StandingRow> getStandings(Long tournamentId, String groupName) {
    ensureStandingsForRegisteredTeams(tournamentId);
    List<TournamentStandingEntity> rows =
        new ArrayList<>(standingRepository.findByTournamentIdOrderByPointsDescNrrDesc(tournamentId));
    if (groupName != null && !groupName.isBlank()) {
      String g = groupName.trim().toUpperCase();
      var teamIdsInGroup =
          tournamentTeamRepository.findByTournamentId(tournamentId).stream()
              .filter(tt -> g.equals(normalizeGroup(tt.getGroupName())))
              .map(TournamentTeamEntity::getTeamId)
              .collect(java.util.stream.Collectors.toSet());
      rows = rows.stream().filter(s -> teamIdsInGroup.contains(s.getTeamId())).toList();
    }
    rows = new ArrayList<>(rows);
    rows.sort(
        Comparator.comparing(TournamentStandingEntity::getPoints)
            .reversed()
            .thenComparing(TournamentStandingEntity::getNrr, Comparator.reverseOrder()));

    List<StandingRow> result = new ArrayList<>();
    int pos = 1;
    for (TournamentStandingEntity s : rows) {
      var team = teamRepository.findById(s.getTeamId()).orElseThrow();
      result.add(
          new StandingRow(
              pos++,
              s.getTeamId(),
              team.getName(),
              team.getShortName(),
              s.getPlayed(),
              s.getWon(),
              s.getLost(),
              s.getTied(),
              s.getNoResult(),
              s.getPoints(),
              s.getNrr()));
    }
    return result;
  }

  public List<GroupStandingsResponse> getGroupedStandings(Long tournamentId) {
    ensureStandingsForRegisteredTeams(tournamentId);
    Map<String, List<TournamentTeamEntity>> groups = new LinkedHashMap<>();
    for (TournamentTeamEntity tt : tournamentTeamRepository.findByTournamentId(tournamentId)) {
      groups.computeIfAbsent(normalizeGroup(tt.getGroupName()), k -> new ArrayList<>()).add(tt);
    }
    if (groups.size() <= 1 && groups.containsKey("A")) {
      return List.of(new GroupStandingsResponse("Overall", getStandings(tournamentId)));
    }
    List<GroupStandingsResponse> out = new ArrayList<>();
    for (String group : groups.keySet()) {
      out.add(new GroupStandingsResponse("Group " + group, getStandings(tournamentId, group)));
    }
    return out;
  }

  private static String normalizeGroup(String groupName) {
    if (groupName == null || groupName.isBlank()) {
      return "A";
    }
    return groupName.trim().toUpperCase();
  }

  private void ensureStandingsForRegisteredTeams(Long tournamentId) {
    for (TournamentTeamEntity tt : tournamentTeamRepository.findByTournamentId(tournamentId)) {
      ensureStanding(tournamentId, tt.getTeamId());
    }
  }

  private int resolveWinPoints(Long tournamentId) {
    return tournamentRepository.findById(tournamentId).map(t -> t.getWinPoints()).orElse(2);
  }

  private int resolveTiePoints(Long tournamentId) {
    return tournamentRepository.findById(tournamentId).map(t -> t.getTiePoints()).orElse(1);
  }

  public List<LeaderboardRow> battingLeaderboard(Long tournamentId) {
    List<PlayerTournamentStatsEntity> stats =
        statsRepository.findByTournamentIdOrderByRunsDesc(tournamentId);
    List<LeaderboardRow> rows = new ArrayList<>();
    int pos = 1;
    for (PlayerTournamentStatsEntity s : stats) {
      if (s.getRuns() == 0) continue;
      String name =
          playerRepository.findById(s.getPlayerId()).map(p -> p.getName()).orElse("Player");
      rows.add(
          new LeaderboardRow(
              pos++, s.getPlayerId(), name, s.getRuns(), s.getBallsFaced(), 0, 0, 0));
    }
    return rows;
  }

  public List<LeaderboardRow> bowlingLeaderboard(Long tournamentId) {
    List<PlayerTournamentStatsEntity> stats =
        statsRepository.findByTournamentIdOrderByWicketsDescRunsConcededAsc(tournamentId);
    List<LeaderboardRow> rows = new ArrayList<>();
    int pos = 1;
    for (PlayerTournamentStatsEntity s : stats) {
      if (s.getWickets() == 0) continue;
      String name =
          playerRepository.findById(s.getPlayerId()).map(p -> p.getName()).orElse("Player");
      rows.add(
          new LeaderboardRow(pos++, s.getPlayerId(), name, 0, 0, s.getWickets(), 0, 0));
    }
    return rows;
  }

  public List<LeaderboardRow> catchesLeaderboard(Long tournamentId) {
    List<PlayerTournamentStatsEntity> stats =
        statsRepository.findByTournamentIdOrderByCatchesDescRunsDesc(tournamentId);
    List<LeaderboardRow> rows = new ArrayList<>();
    int pos = 1;
    for (PlayerTournamentStatsEntity s : stats) {
      if (s.getCatches() == 0) continue;
      String name =
          playerRepository.findById(s.getPlayerId()).map(p -> p.getName()).orElse("Player");
      rows.add(
          new LeaderboardRow(pos++, s.getPlayerId(), name, 0, 0, 0, s.getCatches(), 0));
    }
    return rows;
  }

  public List<LeaderboardRow> mvpLeaderboard(Long tournamentId) {
    List<PlayerTournamentStatsEntity> stats = statsRepository.findByTournamentId(tournamentId);
    List<PlayerTournamentStatsEntity> ranked = new ArrayList<>();
    for (PlayerTournamentStatsEntity s : stats) {
      if (MvpPointsCalculator.calculate(s) > 0) {
        ranked.add(s);
      }
    }
    ranked.sort(
        (a, b) -> {
          int cmp = Integer.compare(MvpPointsCalculator.calculate(b), MvpPointsCalculator.calculate(a));
          if (cmp != 0) return cmp;
          return Integer.compare(b.getRuns(), a.getRuns());
        });
    List<LeaderboardRow> rows = new ArrayList<>();
    int pos = 1;
    for (PlayerTournamentStatsEntity s : ranked) {
      String name =
          playerRepository.findById(s.getPlayerId()).map(p -> p.getName()).orElse("Player");
      rows.add(
          new LeaderboardRow(
              pos++,
              s.getPlayerId(),
              name,
              s.getRuns(),
              s.getBallsFaced(),
              s.getWickets(),
              s.getCatches(),
              MvpPointsCalculator.calculate(s)));
    }
    return rows;
  }

  @Transactional
  public void recomputeFromFinalizedMatches(
      Long tournamentId, Function<MatchEntity, CricketMatchState> stateLoader) {
    for (TournamentTeamEntity tt : tournamentTeamRepository.findByTournamentId(tournamentId)) {
      TournamentStandingEntity standing =
          standingRepository
              .findByTournamentIdAndTeamId(tournamentId, tt.getTeamId())
              .orElseGet(
                  () -> {
                    ensureStanding(tournamentId, tt.getTeamId());
                    return standingRepository
                        .findByTournamentIdAndTeamId(tournamentId, tt.getTeamId())
                        .orElseThrow();
                  });
      resetStanding(standing);
      standingRepository.save(standing);
    }
    statsRepository.deleteByTournamentId(tournamentId);
    List<MatchEntity> finalized =
        matchRepository.findByTournamentIdAndFinalizedAtIsNotNullOrderByMatchNumberAsc(tournamentId);
    for (MatchEntity match : finalized) {
      if (!BracketService.isLeagueOrGroupStage(match)) {
        continue;
      }
      CricketMatchState state = stateLoader.apply(match);
      updateAfterMatch(match, state);
    }
  }

  private static void resetStanding(TournamentStandingEntity s) {
    s.setPlayed(0);
    s.setWon(0);
    s.setLost(0);
    s.setTied(0);
    s.setNoResult(0);
    s.setPoints(0);
    s.setRunsScored(0);
    s.setRunsConceded(0);
    s.setBallsFaced(0);
    s.setBallsBowled(0);
    s.setNrr(BigDecimal.ZERO);
  }
}
