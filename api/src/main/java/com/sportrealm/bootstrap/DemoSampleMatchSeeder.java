package com.sportrealm.bootstrap;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.MatchEntity.TossChoice;
import com.sportrealm.domain.MatchEventEntity;
import com.sportrealm.domain.OrganizationEntity;
import com.sportrealm.domain.PlayerEntity;
import com.sportrealm.domain.SportEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.domain.TournamentSquadEntity;
import com.sportrealm.domain.TournamentTeamEntity;
import com.sportrealm.domain.UserEntity;
import com.sportrealm.repository.MatchEventRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.OrganizationRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.SportRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.TournamentSquadRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import com.sportrealm.repository.UserRepository;
import com.sportrealm.service.LiveScoreService;
import com.sportrealm.service.ScoringService;
import com.sportrealm.service.StandingsService;
import com.sportrealm.service.BracketService;
import com.sportrealm.sport.cricket.CricketMatchState;
import com.sportrealm.sport.cricket.CricketScoringEngine;
import com.sportrealm.sport.cricket.CricketScoringEngine.ScoringException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Seeds published tournaments with live, upcoming, and completed sample matches for UI testing. */
@Component
@Order(100)
public class DemoSampleMatchSeeder implements CommandLineRunner {

  private static final Logger log = LoggerFactory.getLogger(DemoSampleMatchSeeder.class);
  private static final String SAMPLE_SLUG = "inter-college-t20-2026";
  private static final String WEEKEND_SLUG = "weekend-8-over";

  private final UserRepository userRepository;
  private final OrganizationRepository organizationRepository;
  private final SportRepository sportRepository;
  private final TeamRepository teamRepository;
  private final PlayerRepository playerRepository;
  private final TournamentRepository tournamentRepository;
  private final TournamentTeamRepository tournamentTeamRepository;
  private final TournamentSquadRepository squadRepository;
  private final MatchRepository matchRepository;
  private final MatchEventRepository eventRepository;
  private final CricketScoringEngine engine;
  private final ObjectMapper objectMapper;
  private final LiveScoreService liveScoreService;
  private final ScoringService scoringService;
  private final StandingsService standingsService;

  @Value("${sportrealm.demo-sample-data:true}")
  private boolean enabled;

  public DemoSampleMatchSeeder(
      UserRepository userRepository,
      OrganizationRepository organizationRepository,
      SportRepository sportRepository,
      TeamRepository teamRepository,
      PlayerRepository playerRepository,
      TournamentRepository tournamentRepository,
      TournamentTeamRepository tournamentTeamRepository,
      TournamentSquadRepository squadRepository,
      MatchRepository matchRepository,
      MatchEventRepository eventRepository,
      CricketScoringEngine engine,
      ObjectMapper objectMapper,
      LiveScoreService liveScoreService,
      ScoringService scoringService,
      StandingsService standingsService) {
    this.userRepository = userRepository;
    this.organizationRepository = organizationRepository;
    this.sportRepository = sportRepository;
    this.teamRepository = teamRepository;
    this.playerRepository = playerRepository;
    this.tournamentRepository = tournamentRepository;
    this.tournamentTeamRepository = tournamentTeamRepository;
    this.squadRepository = squadRepository;
    this.matchRepository = matchRepository;
    this.eventRepository = eventRepository;
    this.engine = engine;
    this.objectMapper = objectMapper;
    this.liveScoreService = liveScoreService;
    this.scoringService = scoringService;
    this.standingsService = standingsService;
  }

  @Override
  @Transactional
  public void run(String... args) {
    if (!enabled) {
      return;
    }
    try {
      boolean sampleReady =
          tournamentRepository
              .findBySlug(SAMPLE_SLUG)
              .map(
                  t -> {
                    List<MatchEntity> ms =
                        matchRepository.findByTournamentIdOrderByMatchNumberAsc(t.getId());
                    return ms.size() >= 6
                        && ms.stream().anyMatch(m -> m.getStatus() == MatchStatus.COMPLETED);
                  })
              .orElse(false);
      if (!sampleReady) {
        if (tournamentRepository.findBySlug(SAMPLE_SLUG).isPresent()) {
          backfillSampleTournaments();
        } else {
          seedSampleData();
        }
        log.info("Demo sample matches seeded: {} and {}", SAMPLE_SLUG, WEEKEND_SLUG);
      }
      seedDemoT20IfEmpty();
      seedWeekendIfEmpty();
    } catch (ScoringException e) {
      log.error("Failed to seed demo sample matches", e);
    }
  }

  private void seedSampleData() throws ScoringException {
    UserEntity admin =
        userRepository
            .findByEmailIgnoreCase("admin@demo.local")
            .orElseGet(this::createMinimalAdmin);
    OrganizationEntity org =
        organizationRepository.findAll().stream()
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No organization for demo seed"));

    TeamEntity mi = findTeam("Mumbai Strikers").orElseThrow();
    TeamEntity csk = findTeam("Chennai Kings").orElseThrow();
    TeamEntity rcb = findTeam("Bangalore Royals").orElseThrow();
    TeamEntity dc = findTeam("Delhi Capitals XI").orElseThrow();

    SportEntity cricket = sportRepository.findByKeyName("cricket").orElseThrow();

    TournamentEntity t20 = createTournament(org, cricket, admin.getId(), SAMPLE_SLUG,
        "Inter-College T20 2026", 20, "Main Stadium", TournamentStatus.LIVE);
    registerPair(t20.getId(), mi, csk);
    registerPair(t20.getId(), rcb, dc);

    TournamentEntity weekend = createTournament(org, cricket, admin.getId(), WEEKEND_SLUG,
        "Weekend 8-Over Blast", 8, "North Campus Ground", TournamentStatus.LIVE);
    registerPair(weekend.getId(), mi, rcb);
    registerPair(weekend.getId(), csk, dc);

    seedT20Matches(t20, admin.getId(), mi, csk, rcb, dc);
    seedWeekendMatches(weekend, admin.getId(), mi, csk, rcb, dc);
  }

  private void seedT20Matches(
      TournamentEntity t, Long adminId, TeamEntity mi, TeamEntity csk, TeamEntity rcb, TeamEntity dc)
      throws ScoringException {
    Squad miSq = squad(t.getId(), mi.getId());
    Squad cskSq = squad(t.getId(), csk.getId());
    Squad rcbSq = squad(t.getId(), rcb.getId());
    Squad dcSq = squad(t.getId(), dc.getId());

    // Live — MI vs CSK, first innings in progress
    MatchEntity live1 = baseMatch(t, 1, mi.getId(), csk.getId(), null);
    seedLiveInnings(
        live1,
        t.getOversPerInnings(),
        adminId,
        mi.getId(),
        csk.getId(),
        miSq.p1,
        miSq.p2,
        cskSq.p1,
        cskSq.p2,
        52,
        2);

    // Live — RCB vs DC, second innings chase
    MatchEntity live2 = baseMatch(t, 2, rcb.getId(), dc.getId(), null);
    seedLiveSecondInnings(
        live2, t.getOversPerInnings(), adminId, rcb.getId(), dc.getId(), rcbSq, dcSq, 86, 3, 45, 1);

    // Upcoming
    baseMatch(t, 3, mi.getId(), rcb.getId(), Instant.now().plus(2, ChronoUnit.HOURS));
    baseMatch(t, 4, csk.getId(), dc.getId(), Instant.now().plus(1, ChronoUnit.DAYS));

    // Completed
    MatchEntity done1 = baseMatch(t, 5, mi.getId(), dc.getId(), Instant.now().minus(1, ChronoUnit.DAYS));
    seedCompletedWinByRuns(done1, t.getOversPerInnings(), adminId, mi.getId(), dc.getId(), miSq, dcSq, 142, 102);

    MatchEntity done2 = baseMatch(t, 6, csk.getId(), rcb.getId(), Instant.now().minus(2, ChronoUnit.DAYS));
    seedCompletedWinByWickets(done2, t.getOversPerInnings(), adminId, rcb.getId(), csk.getId(), rcbSq, cskSq, 118, 115);
  }

  private void seedDemoT20IfEmpty() throws ScoringException {
    TournamentEntity demo =
        tournamentRepository.findBySlug("demo-t20").orElse(null);
    if (demo == null) {
      return;
    }
    List<MatchEntity> existing =
        matchRepository.findByTournamentIdOrderByMatchNumberAsc(demo.getId());
    if (existing.stream().anyMatch(m -> m.getStatus() == MatchStatus.COMPLETED)) {
      return;
    }

    UserEntity admin =
        userRepository
            .findByEmailIgnoreCase("admin@demo.local")
            .orElseGet(this::createMinimalAdmin);
    TeamEntity mi = findTeam("Mumbai Strikers").orElseThrow();
    TeamEntity csk = findTeam("Chennai Kings").orElseThrow();
    TeamEntity rcb = findTeam("Bangalore Royals").orElseThrow();

    demo.setStatus(TournamentStatus.LIVE);
    tournamentRepository.save(demo);

    Squad miSq = squad(demo.getId(), mi.getId());
    Squad cskSq = squad(demo.getId(), csk.getId());
    Squad rcbSq = squad(demo.getId(), rcb.getId());

    if (existing.stream().noneMatch(m -> m.getStatus() == MatchStatus.LIVE)) {
      MatchEntity live = baseMatch(demo, nextMatchNumber(existing), mi.getId(), csk.getId(), null);
      seedLiveInnings(
          live, demo.getOversPerInnings(), admin.getId(), mi.getId(), csk.getId(),
          miSq.p1, miSq.p2, cskSq.p1, cskSq.p2, 8, 0);
      existing = matchRepository.findByTournamentIdOrderByMatchNumberAsc(demo.getId());
    }

    if (existing.stream().noneMatch(m -> m.getStatus() == MatchStatus.SCHEDULED)) {
      baseMatch(demo, nextMatchNumber(existing), rcb.getId(), mi.getId(), Instant.now().plus(6, ChronoUnit.HOURS));
      existing = matchRepository.findByTournamentIdOrderByMatchNumberAsc(demo.getId());
    }

    MatchEntity done =
        baseMatch(
            demo,
            nextMatchNumber(existing),
            csk.getId(),
            rcb.getId(),
            Instant.now().minus(1, ChronoUnit.DAYS));
    seedCompletedWinByRuns(
        done, demo.getOversPerInnings(), admin.getId(), csk.getId(), rcb.getId(), cskSq, rcbSq, 24, 18);

    log.info("Demo T20 Cup fixtures seeded (demo-t20)");
  }

  private void seedWeekendIfEmpty() throws ScoringException {
    TournamentEntity weekend = tournamentRepository.findBySlug(WEEKEND_SLUG).orElse(null);
    if (weekend == null) {
      return;
    }
    List<MatchEntity> existing =
        matchRepository.findByTournamentIdOrderByMatchNumberAsc(weekend.getId());
    if (!existing.isEmpty()) {
      return;
    }

    UserEntity admin =
        userRepository
            .findByEmailIgnoreCase("admin@demo.local")
            .orElseGet(this::createMinimalAdmin);
    TeamEntity mi = findTeam("Mumbai Strikers").orElseThrow();
    TeamEntity csk = findTeam("Chennai Kings").orElseThrow();
    TeamEntity rcb = findTeam("Bangalore Royals").orElseThrow();
    TeamEntity dc = findTeam("Delhi Capitals XI").orElseThrow();
    seedWeekendMatches(weekend, admin.getId(), mi, csk, rcb, dc);
    log.info("Weekend sample matches seeded ({})", WEEKEND_SLUG);
  }

  private static int nextMatchNumber(List<MatchEntity> existing) {
    return existing.stream().mapToInt(MatchEntity::getMatchNumber).max().orElse(0) + 1;
  }

  private void backfillSampleTournaments() throws ScoringException {
    UserEntity admin =
        userRepository
            .findByEmailIgnoreCase("admin@demo.local")
            .orElseGet(this::createMinimalAdmin);
    TeamEntity mi = findTeam("Mumbai Strikers").orElseThrow();
    TeamEntity csk = findTeam("Chennai Kings").orElseThrow();
    TeamEntity rcb = findTeam("Bangalore Royals").orElseThrow();
    TeamEntity dc = findTeam("Delhi Capitals XI").orElseThrow();

    TournamentEntity t20 = tournamentRepository.findBySlug(SAMPLE_SLUG).orElseThrow();
    List<MatchEntity> t20Matches =
        matchRepository.findByTournamentIdOrderByMatchNumberAsc(t20.getId());
    Squad miSq = squad(t20.getId(), mi.getId());
    Squad cskSq = squad(t20.getId(), csk.getId());
    Squad rcbSq = squad(t20.getId(), rcb.getId());
    Squad dcSq = squad(t20.getId(), dc.getId());

    if (t20Matches.stream().noneMatch(m -> m.getStatus() == MatchStatus.COMPLETED)) {
      MatchEntity done1 =
          baseMatch(
              t20,
              nextMatchNumber(t20Matches),
              mi.getId(),
              dc.getId(),
              Instant.now().minus(1, ChronoUnit.DAYS));
      seedCompletedWinByRuns(
          done1, t20.getOversPerInnings(), admin.getId(), mi.getId(), dc.getId(), miSq, dcSq, 142, 102);
      t20Matches = matchRepository.findByTournamentIdOrderByMatchNumberAsc(t20.getId());
      MatchEntity done2 =
          baseMatch(
              t20,
              nextMatchNumber(t20Matches),
              csk.getId(),
              rcb.getId(),
              Instant.now().minus(2, ChronoUnit.DAYS));
      seedCompletedWinByWickets(
          done2, t20.getOversPerInnings(), admin.getId(), rcb.getId(), csk.getId(), rcbSq, cskSq, 118, 115);
    }

    seedWeekendIfEmpty();
  }

  private void seedWeekendMatches(
      TournamentEntity t, Long adminId, TeamEntity mi, TeamEntity csk, TeamEntity rcb, TeamEntity dc)
      throws ScoringException {
    Squad miSq = squad(t.getId(), mi.getId());
    Squad cskSq = squad(t.getId(), csk.getId());

    MatchEntity live = baseMatch(t, 1, mi.getId(), csk.getId(), null);
    seedLiveInnings(live, t.getOversPerInnings(), adminId, mi.getId(), csk.getId(), miSq.p1, miSq.p2, cskSq.p1, cskSq.p2, 14, 1);

    baseMatch(t, 2, rcb.getId(), dc.getId(), Instant.now().plus(4, ChronoUnit.HOURS));

    MatchEntity done = baseMatch(t, 3, csk.getId(), mi.getId(), Instant.now().minus(3, ChronoUnit.HOURS));
    seedCompletedWinByRuns(done, t.getOversPerInnings(), adminId, csk.getId(), mi.getId(), cskSq, miSq, 78, 62);
  }

  private record Squad(PlayerEntity p1, PlayerEntity p2, PlayerEntity p3) {}

  private void putCaughtWicket(
      ObjectNode ball, PlayerEntity fielder, PlayerEntity bowler, boolean caughtAndBowled) {
    ObjectNode wicket = ball.putObject("wicket");
    if (caughtAndBowled) {
      wicket.put("type", "CAUGHT_BOWLED");
      return;
    }
    wicket.put("type", "CAUGHT");
    wicket.put("fielderId", fielder.getId());
    wicket.put("fielderName", fielder.getName());
  }

  private void putCaughtWicketFromState(ObjectNode ball, CricketMatchState state) {
    ObjectNode wicket = ball.putObject("wicket");
    wicket.put("type", "CAUGHT");
    Long fielderId = state.getBowlerId();
    for (var entry : state.getPlayerStats().entrySet()) {
      if (!entry.getKey().equals(state.getBowlerId()) && entry.getValue().getBallsBowled() > 0) {
        fielderId = entry.getKey();
        break;
      }
    }
    wicket.put("fielderId", fielderId);
    CricketMatchState.PlayerInningsStats fielderStats = state.getPlayerStats().get(fielderId);
    if (fielderStats != null && fielderStats.getName() != null) {
      wicket.put("fielderName", fielderStats.getName());
    }
  }

  private Squad squad(Long tournamentId, Long teamId) {
    List<PlayerEntity> players =
        squadRepository.findByTournamentIdAndTeamId(tournamentId, teamId).stream()
            .map(s -> playerRepository.findById(s.getPlayerId()).orElseThrow())
            .toList();
    return new Squad(players.get(0), players.get(1), players.get(2));
  }

  private MatchEntity baseMatch(
      TournamentEntity t, int num, Long homeId, Long awayId, Instant scheduledAt) {
    MatchEntity m = new MatchEntity();
    m.setTournamentId(t.getId());
    m.setHomeTeamId(homeId);
    m.setAwayTeamId(awayId);
    m.setMatchNumber(num);
    m.setRound("League");
    m.setVenue(t.getVenue());
    m.setScheduledAt(scheduledAt);
    m.setStatus(scheduledAt == null ? MatchStatus.SCHEDULED : MatchStatus.SCHEDULED);
    return matchRepository.save(m);
  }

  private long recordToss(
      MatchEntity match,
      long seq,
      Long adminId,
      Long winnerId,
      String elected,
      CricketMatchState state)
      throws ScoringException {
    match.setTossWinnerTeamId(winnerId);
    match.setTossChoice(TossChoice.valueOf(elected));
    matchRepository.save(match);
    ObjectNode toss = objectMapper.createObjectNode();
    toss.put("winnerTeamId", winnerId);
    toss.put("elected", elected);
    state = engine.applyEvent(state, "match.toss", toss);
    return saveEvent(match, seq, adminId, "match.toss", toss, state);
  }

  private void seedLiveInnings(
      MatchEntity match,
      int maxOvers,
      Long adminId,
      Long homeId,
      Long awayId,
      PlayerEntity striker,
      PlayerEntity nonStriker,
      PlayerEntity bowler,
      PlayerEntity fielder,
      int legalBalls,
      int wicketsToTake)
      throws ScoringException {
    match.setStatus(MatchStatus.LIVE);
    matchRepository.save(match);

    CricketMatchState state =
        engine.initialState(match.getId(), homeId, awayId, maxOvers);
    long seq = 1;
    seq = recordToss(match, seq, adminId, homeId, "BAT", state);
    state = reloadState(match, maxOvers);

    ObjectNode inn = objectMapper.createObjectNode();
    inn.put("inningsNumber", 1);
    inn.put("battingTeamId", homeId);
    inn.put("bowlingTeamId", awayId);
    inn.put("strikerId", striker.getId());
    inn.put("nonStrikerId", nonStriker.getId());
    inn.put("bowlerId", bowler.getId());
    inn.put("strikerName", striker.getName());
    inn.put("nonStrikerName", nonStriker.getName());
    inn.put("bowlerName", bowler.getName());
    state = engine.applyEvent(state, "innings.start", inn);
    seq = saveEvent(match, seq, adminId, "innings.start", inn, state);

    int wickets = 0;
    for (int i = 0; i < legalBalls; i++) {
      ObjectNode ball = objectMapper.createObjectNode();
      int runs = (i % 6 == 5) ? 4 : (i % 4);
      ball.put("runsOffBat", runs);
      ball.put("isLegalDelivery", true);
      ObjectNode extras = ball.putObject("extras");
      extras.put("type", "NONE");
      extras.put("runs", 0);
      if (wickets < wicketsToTake && i == legalBalls / 2) {
        putCaughtWicket(ball, fielder, bowler, false);
        wickets++;
      }
      state = engine.applyEvent(state, "ball.bowled", ball);
      seq = saveEvent(match, seq, adminId, "ball.bowled", ball, state);
    }

    match.setStatus(MatchStatus.LIVE);
    matchRepository.save(match);
    liveScoreService.saveState(match.getId(), state);
  }

  private void seedLiveSecondInnings(
      MatchEntity match,
      int maxOvers,
      Long adminId,
      Long homeId,
      Long awayId,
      Squad homeSq,
      Squad awaySq,
      int inn1Runs,
      int inn1Wkts,
      int chaseBalls,
      int chaseWkts)
      throws ScoringException {
    matchRepository.save(match);

    CricketMatchState state =
        engine.initialState(match.getId(), homeId, awayId, maxOvers);
    long seq = 1;
    seq = recordToss(match, seq, adminId, awayId, "BAT", state);
    state = reloadState(match, maxOvers);

    // First innings simulated via direct state + innings.start for away
    ObjectNode inn1 = objectMapper.createObjectNode();
    inn1.put("inningsNumber", 1);
    inn1.put("battingTeamId", awayId);
    inn1.put("bowlingTeamId", homeId);
    inn1.put("strikerId", awaySq.p1.getId());
    inn1.put("nonStrikerId", awaySq.p2.getId());
    inn1.put("bowlerId", homeSq.p1.getId());
    inn1.put("strikerName", awaySq.p1.getName());
    inn1.put("nonStrikerName", awaySq.p2.getName());
    inn1.put("bowlerName", homeSq.p1.getName());
    state = engine.applyEvent(state, "innings.start", inn1);
    seq = saveEvent(match, seq, adminId, "innings.start", inn1, state);

    for (int i = 0; i < 12; i++) {
      ObjectNode ball = objectMapper.createObjectNode();
      ball.put("runsOffBat", Math.min(8, inn1Runs / 12));
      ball.put("isLegalDelivery", true);
      ObjectNode extras = ball.putObject("extras");
      extras.put("type", "NONE");
      extras.put("runs", 0);
      state = engine.applyEvent(state, "ball.bowled", ball);
      seq = saveEvent(match, seq, adminId, "ball.bowled", ball, state);
    }
    state.setInnings1Runs(inn1Runs);
    state.setInnings1Wickets(inn1Wkts);
    state.setInnings1Overs(inn1Runs / 12);
    state.setInnings1Balls(0);
    state.setInnings1BattingTeamId(awayId);
    state.setStatus("INNINGS_BREAK");
    state.setInningsStarted(false);

    ObjectNode inn2 = objectMapper.createObjectNode();
    inn2.put("inningsNumber", 2);
    inn2.put("battingTeamId", homeId);
    inn2.put("bowlingTeamId", awayId);
    inn2.put("strikerId", homeSq.p1.getId());
    inn2.put("nonStrikerId", homeSq.p2.getId());
    inn2.put("bowlerId", awaySq.p3.getId());
    inn2.put("strikerName", homeSq.p1.getName());
    inn2.put("nonStrikerName", homeSq.p2.getName());
    inn2.put("bowlerName", awaySq.p3.getName());
    state = engine.applyEvent(state, "innings.start", inn2);
    seq = saveEvent(match, seq, adminId, "innings.start", inn2, state);

    int wkts = 0;
    for (int i = 0; i < chaseBalls; i++) {
      ObjectNode ball = objectMapper.createObjectNode();
      ball.put("runsOffBat", i % 3);
      ball.put("isLegalDelivery", true);
      ObjectNode extras = ball.putObject("extras");
      extras.put("type", "NONE");
      extras.put("runs", 0);
      if (wkts < chaseWkts && i == chaseBalls / 3) {
        ball.putObject("wicket").put("type", "BOWLED");
        wkts++;
      }
      state = engine.applyEvent(state, "ball.bowled", ball);
      seq = saveEvent(match, seq, adminId, "ball.bowled", ball, state);
    }

    match.setStatus(MatchStatus.LIVE);
    matchRepository.save(match);
    liveScoreService.saveState(match.getId(), state);
  }

  private void seedCompletedWinByRuns(
      MatchEntity match,
      int maxOvers,
      Long adminId,
      Long winnerHomeId,
      Long loserAwayId,
      Squad winSq,
      Squad loseSq,
      int winRuns,
      int loseRuns)
      throws ScoringException {
    finishTwoInningsMatch(
        match, maxOvers, adminId, winnerHomeId, loserAwayId, winSq, loseSq, winRuns, loseRuns, true);
  }

  private void seedCompletedWinByWickets(
      MatchEntity match,
      int maxOvers,
      Long adminId,
      Long winnerAwayId,
      Long loserHomeId,
      Squad winSq,
      Squad loseSq,
      int firstInningsRuns,
      int chaseRuns)
      throws ScoringException {
    finishTwoInningsMatch(
        match,
        maxOvers,
        adminId,
        loserHomeId,
        winnerAwayId,
        loseSq,
        winSq,
        firstInningsRuns,
        chaseRuns,
        false);
  }

  private void finishTwoInningsMatch(
      MatchEntity match,
      int maxOvers,
      Long adminId,
      Long firstBatHome,
      Long firstBatAway,
      Squad firstSq,
      Squad secondSq,
      int firstRuns,
      int secondRuns,
      boolean firstBattingTeamWinsByRuns)
      throws ScoringException {
    Long homeId = match.getHomeTeamId();
    Long awayId = match.getAwayTeamId();
    Long firstBat = firstBatHome.equals(homeId) ? homeId : awayId;
    Long secondBat = firstBat.equals(homeId) ? awayId : homeId;
    Squad batSq = firstBat.equals(firstBatHome) ? firstSq : secondSq;
    Squad bowlSq = firstBat.equals(firstBatHome) ? secondSq : firstSq;

    matchRepository.save(match);

    CricketMatchState state = engine.initialState(match.getId(), homeId, awayId, maxOvers);
    long seq = 1;
    seq = recordToss(match, seq, adminId, firstBat, "BAT", state);
    state = reloadState(match, maxOvers);

    ObjectNode inn1 = objectMapper.createObjectNode();
    inn1.put("inningsNumber", 1);
    inn1.put("battingTeamId", firstBat);
    inn1.put("bowlingTeamId", secondBat);
    inn1.put("strikerId", batSq.p1.getId());
    inn1.put("nonStrikerId", batSq.p2.getId());
    inn1.put("bowlerId", bowlSq.p1.getId());
    state = engine.applyEvent(state, "innings.start", inn1);
    seq = saveEvent(match, seq, adminId, "innings.start", inn1, state);

    seq = playQuickInnings(state, match, seq, adminId, firstRuns, 3);
    state = reloadState(match, maxOvers);

    ObjectNode endInn1 = objectMapper.createObjectNode();
    state = engine.applyEvent(state, "innings.end", endInn1);
    seq = saveEvent(match, seq, adminId, "innings.end", endInn1, state);
    state = reloadState(match, maxOvers);

    ObjectNode inn2 = objectMapper.createObjectNode();
    inn2.put("inningsNumber", 2);
    inn2.put("battingTeamId", secondBat);
    inn2.put("bowlingTeamId", firstBat);
    inn2.put("strikerId", bowlSq.p1.getId());
    inn2.put("nonStrikerId", bowlSq.p2.getId());
    inn2.put("bowlerId", batSq.p1.getId());
    state = engine.applyEvent(state, "innings.start", inn2);
    seq = saveEvent(match, seq, adminId, "innings.start", inn2, state);

    seq = playQuickInnings(state, match, seq, adminId, secondRuns, 10);
    state = reloadState(match, maxOvers);

    ObjectNode end = objectMapper.createObjectNode();
    if (firstBattingTeamWinsByRuns) {
      end.put("resultType", "WIN_RUNS");
      end.put("winnerTeamId", firstBat);
      end.put("margin", firstRuns - secondRuns);
      end.put("marginUnit", "RUNS");
    } else {
      end.put("resultType", "WIN_WICKETS");
      end.put("winnerTeamId", secondBat);
      end.put("margin", 10 - state.getWickets());
      end.put("marginUnit", "WICKETS");
    }
    state = engine.applyEvent(state, "match.end", end);
    saveEvent(match, seq, adminId, "match.end", end, state);
    state.setStatus("COMPLETED");

    match.setStatus(MatchStatus.COMPLETED);
    match.setFinalizedAt(java.time.Instant.now());
    match.setWinnerTeamId(state.getWinnerTeamId());
    match.setResultType(state.getResultType());
    match.setMargin(state.getMargin());
    match.setMarginUnit(state.getMarginUnit());
    matchRepository.save(match);
    liveScoreService.saveState(match.getId(), state);

    if (BracketService.isLeagueOrGroupStage(match)) {
      TournamentEntity tournament =
          tournamentRepository
              .findById(match.getTournamentId())
              .orElseThrow(() -> new IllegalStateException("Tournament missing for demo match"));
      CricketMatchState finalState = scoringService.loadOrInitState(match, tournament);
      standingsService.updateAfterMatch(match, finalState);
    }
  }

  private long playQuickInnings(
      CricketMatchState state,
      MatchEntity match,
      long seq,
      Long adminId,
      int targetRuns,
      int maxWkts)
      throws ScoringException {
    if (!state.isInningsStarted()) {
      throw new ScoringException("Cannot play balls before innings.start");
    }
    int runs = state.getRuns();
    int balls = 0;
    int wkts = state.getWickets();
    while (runs < targetRuns && balls < 120 && wkts < maxWkts) {
      ObjectNode ball = objectMapper.createObjectNode();
      int maxBalls = state.getMaxOvers() * 6;
      int remainingBalls = Math.max(1, maxBalls - balls);
      int needed = targetRuns - runs;
      int scored = Math.min(6, Math.max(1, (needed + remainingBalls - 1) / remainingBalls));
      ball.put("runsOffBat", scored);
      ball.put("isLegalDelivery", true);
      ObjectNode extras = ball.putObject("extras");
      extras.put("type", "NONE");
      extras.put("runs", 0);
      if (wkts < maxWkts && balls > 0 && balls % 24 == 0) {
        putCaughtWicketFromState(ball, state);
        wkts++;
      }
      state = engine.applyEvent(state, "ball.bowled", ball);
      saveEvent(match, seq++, adminId, "ball.bowled", ball, state);
      runs = state.getRuns();
      balls++;
      if ("COMPLETED".equals(state.getStatus())
          || "RESULT_PENDING".equals(state.getStatus())
          || "INNINGS_BREAK".equals(state.getStatus())) {
        break;
      }
      if (runs >= targetRuns) {
        break;
      }
    }
    return seq;
  }

  private CricketMatchState reloadState(MatchEntity match, int maxOvers) throws ScoringException {
    CricketMatchState state =
        engine.initialState(match.getId(), match.getHomeTeamId(), match.getAwayTeamId(), maxOvers);
    for (MatchEventEntity event : eventRepository.findByMatchIdOrderBySequenceNumAsc(match.getId())) {
      state = engine.applyEvent(state, event.getEventType(), engine.parsePayload(event.getPayloadJson()));
    }
    return state;
  }

  private long saveEvent(
      MatchEntity match,
      long seq,
      Long adminId,
      String type,
      ObjectNode payload,
      CricketMatchState state)
      throws ScoringException {
    MatchEventEntity event = new MatchEventEntity();
    event.setMatchId(match.getId());
    event.setSequenceNum(seq);
    event.setEventType(type);
    event.setCreatedBy(adminId);
    try {
      event.setPayloadJson(objectMapper.writeValueAsString(payload));
    } catch (Exception e) {
      throw new ScoringException("Payload write failed");
    }
    eventRepository.saveAndFlush(event);
    liveScoreService.saveState(match.getId(), state);
    return seq + 1;
  }

  private TournamentEntity createTournament(
      OrganizationEntity org,
      SportEntity cricket,
      Long adminId,
      String slug,
      String name,
      int overs,
      String venue,
      TournamentStatus status) {
    TournamentEntity t = new TournamentEntity();
    t.setOrgId(org.getId());
    t.setSportId(cricket.getId());
    t.setName(name);
    t.setSlug(slug);
    t.setOversPerInnings(overs);
    t.setVenue(venue);
    t.setStatus(status);
    return tournamentRepository.save(t);
  }

  private void registerPair(Long tournamentId, TeamEntity a, TeamEntity b) {
    for (TeamEntity team : List.of(a, b)) {
      if (!tournamentTeamRepository.existsByTournamentIdAndTeamId(tournamentId, team.getId())) {
        TournamentTeamEntity tt = new TournamentTeamEntity();
        tt.setTournamentId(tournamentId);
        tt.setTeamId(team.getId());
        tournamentTeamRepository.save(tt);
      }
      List<PlayerEntity> existing =
          squadRepository.findByTournamentIdAndTeamId(tournamentId, team.getId()).stream()
              .map(s -> playerRepository.findById(s.getPlayerId()).orElseThrow())
              .toList();
      if (existing.size() >= 3) {
        continue;
      }
      int start = existing.size() + 1;
      for (int i = start; i <= 3; i++) {
        PlayerEntity p = new PlayerEntity();
        p.setOrgId(team.getOrgId());
        p.setName(team.getShortName() + " Demo " + i);
        playerRepository.save(p);
        TournamentSquadEntity sq = new TournamentSquadEntity();
        sq.setTournamentId(tournamentId);
        sq.setTeamId(team.getId());
        sq.setPlayerId(p.getId());
        squadRepository.save(sq);
      }
    }
  }

  private java.util.Optional<TeamEntity> findTeam(String name) {
    return teamRepository.findAll().stream().filter(t -> name.equals(t.getName())).findFirst();
  }

  private UserEntity createMinimalAdmin() {
    throw new IllegalStateException(
        "Run app once with empty DB or ensure admin@demo.local exists before sample match seed");
  }
}
