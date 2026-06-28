package com.sportrealm.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEventEntity;
import com.sportrealm.domain.PlayerEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.dto.MatchSquadResponse;
import com.sportrealm.dto.SquadPlayerResponse;
import com.sportrealm.dto.scorecard.BatterScorecardRow;
import com.sportrealm.dto.scorecard.BowlerScorecardRow;
import com.sportrealm.dto.scorecard.ExtrasBreakdown;
import com.sportrealm.dto.scorecard.FallOfWicketRow;
import com.sportrealm.dto.scorecard.InningsScorecard;
import com.sportrealm.dto.scorecard.ScorecardResponse;
import com.sportrealm.repository.MatchEventRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.sport.cricket.CricketMatchState;
import com.sportrealm.sport.cricket.CricketScoringEngine;
import com.sportrealm.sport.cricket.CricketScoringEngine.ScoringException;
import com.sportrealm.util.CricketDismissalUtils;
import com.sportrealm.util.CricketNameUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class ScorecardService {

  private static final Set<String> REPLAY_TOLERANT_EVENTS =
      Set.of(
          "match.pause",
          "match.resume",
          "match.abandon",
          "match.score.edit",
          "bowler.select");

  private final MatchEventRepository eventRepository;
  private final CricketScoringEngine engine;
  private final TeamRepository teamRepository;
  private final PlayerRepository playerRepository;
  private final PlayerService playerService;
  private final PlayerRoleService playerRoleService;
  private final PlayingXiService playingXiService;

  public ScorecardService(
      MatchEventRepository eventRepository,
      CricketScoringEngine engine,
      TeamRepository teamRepository,
      PlayerRepository playerRepository,
      PlayerService playerService,
      PlayerRoleService playerRoleService,
      PlayingXiService playingXiService) {
    this.eventRepository = eventRepository;
    this.engine = engine;
    this.teamRepository = teamRepository;
    this.playerRepository = playerRepository;
    this.playerService = playerService;
    this.playerRoleService = playerRoleService;
    this.playingXiService = playingXiService;
  }

  public ScorecardResponse buildScorecard(
      MatchEntity match, int maxOvers, CricketMatchState liveState) {
    List<MatchEventEntity> events =
        eventRepository.findByMatchIdOrderBySequenceNumAsc(match.getId());
    ScorecardResponse response;
    if (!events.isEmpty()) {
      ScorecardResponse fromEvents = buildFromEvents(match, maxOvers, events);
      if (!fromEvents.innings().isEmpty()) {
        response = fromEvents;
      } else if (liveState != null
          && (liveState.isMatchStarted()
              || liveState.isInningsStarted()
              || liveState.getInnings() > 0)) {
        response = buildFromLiveState(match, liveState);
      } else {
        return new ScorecardResponse(List.of());
      }
    } else if (liveState != null
        && (liveState.isMatchStarted()
            || liveState.isInningsStarted()
            || liveState.getInnings() > 0)) {
      response = buildFromLiveState(match, liveState);
    } else {
      return new ScorecardResponse(List.of());
    }
    return mergeLiveCreaseIntoScorecard(match, response, liveState);
  }

  /** Ensures striker / non-striker on the crease appear on the live innings card immediately. */
  private ScorecardResponse mergeLiveCreaseIntoScorecard(
      MatchEntity match, ScorecardResponse response, CricketMatchState liveState) {
    if (liveState == null || response.innings().isEmpty()) {
      return response;
    }
    String status = liveState.getStatus();
    if (status == null || (!"LIVE".equals(status) && !"STOPPED".equals(status))) {
      return response;
    }
    if (liveState.getBattingTeamId() == null) {
      return response;
    }
    List<InningsScorecard> innings = new ArrayList<>(response.innings());
    int liveIdx = innings.size() - 1;
    InningsScorecard liveCard = innings.get(liveIdx);
    innings.set(
        liveIdx,
        ensureCreaseBattersListed(match, liveCard, liveState, liveState.getBattingTeamId()));
    return new ScorecardResponse(innings);
  }

  public MatchSquadResponse buildSquad(MatchEntity match, Long teamId) {
    List<SquadPlayerResponse> players =
        playerService.lineupFromTeamMembers(teamId).stream()
            .map(
                p ->
                    new SquadPlayerResponse(
                        p.id(),
                        p.name(),
                        CricketNameUtils.shortName(p.name()),
                        p.primaryRole(),
                        p.primaryRoleLabel(),
                        p.bowlingStyle()))
            .toList();
    return new MatchSquadResponse(
        teamId, teamName(teamId), teamShortName(teamId), players);
  }

  private ScorecardResponse buildFromEvents(
      MatchEntity match, int maxOvers, List<MatchEventEntity> events) {
    try {
      CricketMatchState state =
          engine.initialState(
              match.getId(), match.getHomeTeamId(), match.getAwayTeamId(), maxOvers);
      List<InningsSnapshot> snapshots = new ArrayList<>();
      InningsTracker tracker = null;

      for (MatchEventEntity event : events) {
        JsonNode payload = engine.parsePayload(event.getPayloadJson());
        if ("innings.start".equals(event.getEventType())
            || "superover.start".equals(event.getEventType())) {
          if (tracker != null) {
            snapshots.add(tracker.snapshot(state));
          }
          state = applyEventLenient(state, event.getEventType(), payload);
          tracker =
              new InningsTracker(
                  payload, match.getTournamentId(), event.getEventType(), copyStats(state));
          continue;
        }
        state = applyEventLenient(state, event.getEventType(), payload);
        if (tracker != null && "ball.bowled".equals(event.getEventType())) {
          tracker.recordBall(payload, state);
        }
        if (tracker != null && "batsman.retire".equals(event.getEventType())) {
          tracker.recordReplacement(payload);
        }
      }
      if (tracker != null) {
        snapshots.add(tracker.snapshot(state));
      }
      return new ScorecardResponse(buildInningsCards(match, snapshots));
    } catch (ScoringException e) {
      return new ScorecardResponse(List.of());
    }
  }

  private List<InningsScorecard> buildInningsCards(MatchEntity match, List<InningsSnapshot> snapshots) {
    List<InningsScorecard> cards = new ArrayList<>();
    Long inn1BattingTeamId = null;
    for (InningsSnapshot snapshot : snapshots) {
      cards.add(snapshot.toInningsScorecard(this, match, inn1BattingTeamId));
      if (snapshot.inningsNumber() == 1) {
        inn1BattingTeamId = snapshot.battingTeamId();
      }
    }
    return cards;
  }

  private static Map<Long, CricketMatchState.PlayerInningsStats> copyStats(
      CricketMatchState state) {
    Map<Long, CricketMatchState.PlayerInningsStats> copy = new LinkedHashMap<>();
    state.getPlayerStats().forEach((id, s) -> copy.put(id, cloneStats(s)));
    return copy;
  }

  private CricketMatchState applyEventLenient(
      CricketMatchState state, String eventType, JsonNode payload) throws ScoringException {
    try {
      return engine.applyEvent(state, eventType, payload);
    } catch (ScoringException e) {
      if (REPLAY_TOLERANT_EVENTS.contains(eventType)) {
        return state;
      }
      throw e;
    }
  }

  private ScorecardResponse buildFromLiveState(MatchEntity match, CricketMatchState state) {
    List<InningsScorecard> innings = new ArrayList<>();

    if (state.getInnings1BattingTeamId() != null
        && (state.getInnings() >= 2
            || "INNINGS_BREAK".equals(state.getStatus())
            || "COMPLETED".equals(state.getStatus())
            || state.getMainInnings2Runs() > 0)) {
      Long bowlId = otherTeamId(match, state.getInnings1BattingTeamId());
      Set<Long> batIds = resolveBattingPlayerIds(match, state.getInnings1BattingTeamId());
      Set<Long> bowlIds = squadPlayerIds(bowlId);
      innings.add(
          buildInningsCardFromSnapshot(
              match,
              1,
              state.getInnings1BattingTeamId(),
              bowlId,
              state.getInnings1Runs(),
              state.getInnings1Wickets(),
              state.getInnings1Overs(),
              state.getInnings1Balls(),
              filterStatsForTeams(
                  state.getPlayerStats(), batIds, bowlIds, Set.of(), null, null)));
    }

    if (state.isInningsStarted() || state.getInnings() >= 2 || state.getMainInnings2Runs() > 0) {
      Long batId = resolveInnings2BattingTeamId(match, state);
      Long bowlId = batId == null ? null : otherTeamId(match, batId);
      if (batId != null && bowlId != null) {
        Set<Long> batIds = resolveBattingPlayerIds(match, batId);
        Set<Long> bowlIds = squadPlayerIds(bowlId);
        Set<Long> playingXiIds = playingXiIds(match.getId(), batId);
        int inningsNum = state.getInnings() >= 2 ? 2 : 1;
        int runs =
            inningsNum == 2 && (state.getMainInnings2Runs() > 0 || state.getInnings() >= 2)
                ? state.getMainInnings2Runs()
                : state.getRuns();
        int wickets =
            inningsNum == 2 && (state.getMainInnings2Runs() > 0 || state.getInnings() >= 2)
                ? state.getMainInnings2Wickets()
                : state.getWickets();
        int overs =
            inningsNum == 2 && (state.getMainInnings2Runs() > 0 || state.getInnings() >= 2)
                ? state.getMainInnings2Overs()
                : state.getOvers();
        int balls =
            inningsNum == 2 && (state.getMainInnings2Runs() > 0 || state.getInnings() >= 2)
                ? state.getMainInnings2Balls()
                : state.getBalls();
        Map<Long, CricketMatchState.PlayerInningsStats> filtered =
            filterStatsForTeams(
                state.getPlayerStats(),
                batIds,
                bowlIds,
                playingXiIds,
                state.getStrikerId(),
                state.getNonStrikerId());
        InningsScorecard current =
            buildInningsCardFromSnapshot(
                match, inningsNum, batId, bowlId, runs, wickets, overs, balls, filtered);
        current = ensureCreaseBattersListed(match, current, state, batId);
        if (inningsNum == 2 && innings.stream().noneMatch(i -> i.inningsNumber() == 2)) {
          innings.add(current);
        } else if (inningsNum == 1 && innings.isEmpty()) {
          innings.add(current);
        } else if (inningsNum == 2 && !innings.isEmpty()) {
          innings.set(innings.size() - 1, current);
        } else if (inningsNum == 2) {
          innings.add(current);
        }
      }
    }

    return new ScorecardResponse(innings);
  }

  private Long resolveInnings2BattingTeamId(MatchEntity match, CricketMatchState state) {
    Long batId = state.getMainInnings2BattingTeamId();
    if (batId == null) {
      batId = state.getBattingTeamId();
    }
    if (batId != null
        && state.getInnings1BattingTeamId() != null
        && batId.equals(state.getInnings1BattingTeamId())) {
      batId = otherTeamId(match, state.getInnings1BattingTeamId());
    }
    return batId;
  }

  private static Long otherTeamId(MatchEntity match, Long teamId) {
    return teamId.equals(match.getHomeTeamId()) ? match.getAwayTeamId() : match.getHomeTeamId();
  }

  private Set<Long> playingXiIds(Long matchId, Long teamId) {
    if (matchId == null || teamId == null) {
      return Set.of();
    }
    List<Long> ids = playingXiService.playerIdsForTeam(matchId, teamId);
    return ids.isEmpty() ? Set.of() : new HashSet<>(ids);
  }

  /** Playing XI when confirmed; otherwise full squad (legacy matches). */
  private Set<Long> resolveBattingPlayerIds(MatchEntity match, Long teamId) {
    Set<Long> xiIds = playingXiIds(match.getId(), teamId);
    return xiIds.isEmpty() ? squadPlayerIds(teamId) : xiIds;
  }

  List<String> yetToBatFromPlayingXi(
      MatchEntity match, Long teamId, List<BatterScorecardRow> batters) {
    Set<Long> xiIds = playingXiIds(match.getId(), teamId);
    List<String> names =
        xiIds.isEmpty()
            ? squadNames(match.getTournamentId(), teamId)
            : playerService.lineupFromTeamMembers(teamId).stream()
                .filter(p -> xiIds.contains(p.id()))
                .map(p -> p.name())
                .toList();
    List<String> yetToBat = new ArrayList<>();
    for (String name : names) {
      boolean listed = batters.stream().anyMatch(b -> b.name().equals(name));
      if (!listed) {
        yetToBat.add(name);
      }
    }
    return yetToBat;
  }

  private Set<Long> squadPlayerIds(Long teamId) {
    if (teamId == null) {
      return Set.of();
    }
    return playerService.lineupFromTeamMembers(teamId).stream()
        .map(p -> p.id())
        .collect(java.util.stream.Collectors.toCollection(HashSet::new));
  }

  private static Map<Long, CricketMatchState.PlayerInningsStats> filterStatsForTeams(
      Map<Long, CricketMatchState.PlayerInningsStats> all,
      Set<Long> battingTeamPlayerIds,
      Set<Long> bowlingTeamPlayerIds,
      Set<Long> playingXiIds,
      Long strikerId,
      Long nonStrikerId) {
    if (all == null || all.isEmpty()) {
      return Map.of();
    }
    Map<Long, CricketMatchState.PlayerInningsStats> filtered = new LinkedHashMap<>();
    for (Map.Entry<Long, CricketMatchState.PlayerInningsStats> e : all.entrySet()) {
      Long id = e.getKey();
      CricketMatchState.PlayerInningsStats s = e.getValue();
      boolean onCrease = id.equals(strikerId) || id.equals(nonStrikerId);
      boolean inPlayingXi = playingXiIds.isEmpty() || playingXiIds.contains(id);
      boolean substituteOnCrease = onCrease && !playingXiIds.isEmpty() && !playingXiIds.contains(id);
      boolean battingEligible =
          battingTeamPlayerIds.contains(id)
              && ((inPlayingXi && (s.getBalls() > 0 || s.isOut() || onCrease)) || substituteOnCrease);
      boolean bowling = bowlingTeamPlayerIds.contains(id) && s.getBallsBowled() > 0;
      if (battingEligible || bowling) {
        filtered.put(id, cloneStats(s));
      }
    }
    return filtered;
  }

  private static Map<Long, CricketMatchState.PlayerInningsStats> filterStatsForTeams(
      Map<Long, CricketMatchState.PlayerInningsStats> all,
      Set<Long> battingTeamPlayerIds,
      Set<Long> bowlingTeamPlayerIds,
      Long strikerId,
      Long nonStrikerId) {
    return filterStatsForTeams(
        all, battingTeamPlayerIds, bowlingTeamPlayerIds, Set.of(), strikerId, nonStrikerId);
  }

  private static Map<Long, CricketMatchState.PlayerInningsStats> filterStatsForTeams(
      Map<Long, CricketMatchState.PlayerInningsStats> all,
      Set<Long> battingTeamPlayerIds,
      Set<Long> bowlingTeamPlayerIds) {
    return filterStatsForTeams(all, battingTeamPlayerIds, bowlingTeamPlayerIds, null, null);
  }

  private static CricketMatchState.PlayerInningsStats cloneStats(
      CricketMatchState.PlayerInningsStats s) {
    CricketMatchState.PlayerInningsStats c = new CricketMatchState.PlayerInningsStats();
    c.setPlayerId(s.getPlayerId());
    c.setName(s.getName());
    c.setRuns(s.getRuns());
    c.setBalls(s.getBalls());
    c.setFours(s.getFours());
    c.setSixes(s.getSixes());
    c.setWickets(s.getWickets());
    c.setBallsBowled(s.getBallsBowled());
    c.setRunsConceded(s.getRunsConceded());
    c.setOut(s.isOut());
    c.setRetiredHurt(s.isRetiredHurt());
    c.setWicketType(s.getWicketType());
    c.setDismissalBowlerId(s.getDismissalBowlerId());
    c.setDismissalBowlerName(s.getDismissalBowlerName());
    c.setDismissalFielderId(s.getDismissalFielderId());
    c.setDismissalFielderName(s.getDismissalFielderName());
    return c;
  }

  private InningsScorecard buildInningsCardFromSnapshot(
      MatchEntity match,
      int inningsNumber,
      Long battingTeamId,
      Long bowlingTeamId,
      int totalRuns,
      int totalWickets,
      int overs,
      int balls,
      Map<Long, CricketMatchState.PlayerInningsStats> playerStats) {
    List<BatterScorecardRow> batters = new ArrayList<>();
    Set<Long> battingSquadIds = squadPlayerIds(battingTeamId);
    Set<Long> battingXiIds = playingXiIds(match.getId(), battingTeamId);
    for (CricketMatchState.PlayerInningsStats s : playerStats.values()) {
      if (!battingSquadIds.isEmpty() && !battingSquadIds.contains(s.getPlayerId())) {
        continue;
      }
      if (!battingXiIds.isEmpty()
          && !battingXiIds.contains(s.getPlayerId())
          && s.getBalls() <= 0
          && !s.isOut()) {
        continue;
      }
      if (s.getBalls() <= 0 && !s.isOut()) {
        continue;
      }
      if (s.getBallsBowled() > 0 && s.getBalls() == 0 && !s.isOut()) {
        continue;
      }
      String name = s.getName() != null ? s.getName() : playerName(s.getPlayerId());
      batters.add(
          new BatterScorecardRow(
              s.getPlayerId(),
              name,
              CricketNameUtils.shortName(name),
              s.getRuns(),
              s.getBalls(),
              s.getFours(),
              s.getSixes(),
              CricketNameUtils.strikeRate(s.getRuns(), s.getBalls()),
              formatDismissal(s),
              s.isOut()));
    }

    List<String> yetToBat = yetToBatFromPlayingXi(match, battingTeamId, batters);

    List<BowlerScorecardRow> bowlers = new ArrayList<>();
    Set<Long> bowlingSquadIds = squadPlayerIds(bowlingTeamId);
    for (CricketMatchState.PlayerInningsStats s : playerStats.values()) {
      if (s.getBallsBowled() <= 0) {
        continue;
      }
      if (!bowlingSquadIds.isEmpty() && !bowlingSquadIds.contains(s.getPlayerId())) {
        continue;
      }
      String name = s.getName() != null ? s.getName() : playerName(s.getPlayerId());
      bowlers.add(
          new BowlerScorecardRow(
              s.getPlayerId(),
              name,
              CricketNameUtils.shortName(name),
              CricketNameUtils.formatOversFromBalls(s.getBallsBowled()),
              0,
              s.getRunsConceded(),
              s.getWickets(),
              CricketNameUtils.economy(s.getRunsConceded(), s.getBallsBowled())));
    }

    String totalDisplay =
        totalRuns + "/" + totalWickets + " (" + CricketNameUtils.formatOvers(overs, balls) + " ov)";

    return new InningsScorecard(
        inningsNumber,
        battingTeamId,
        teamName(battingTeamId),
        teamShortName(battingTeamId),
        bowlingTeamId,
        teamName(bowlingTeamId),
        teamShortName(bowlingTeamId),
        totalRuns,
        totalWickets,
        overs,
        balls,
        totalDisplay,
        new ExtrasBreakdown(0, 0, 0, 0, 0, 0, ""),
        batters,
        yetToBat,
        List.of(),
        bowlers,
        null);
  }

  private InningsScorecard ensureCreaseBattersListed(
      MatchEntity match, InningsScorecard card, CricketMatchState state, Long battingTeamId) {
    if (state == null || card == null || state.getBattingTeamId() == null) {
      return card;
    }
    Long creaseBattingTeamId = state.getBattingTeamId();
    List<BatterScorecardRow> batters = new ArrayList<>(card.batters());
    Set<Long> seen =
        batters.stream()
            .map(BatterScorecardRow::playerId)
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

    appendCreaseBatterIfMissing(
        match, batters, seen, state.getStrikerId(), state.getStrikerName(), state, creaseBattingTeamId);
    appendCreaseBatterIfMissing(
        match,
        batters,
        seen,
        state.getNonStrikerId(),
        state.getNonStrikerName(),
        state,
        creaseBattingTeamId);

    List<String> yetToBat = yetToBatFromPlayingXi(match, creaseBattingTeamId, batters);

    return new InningsScorecard(
        card.inningsNumber(),
        card.battingTeamId() != null ? card.battingTeamId() : creaseBattingTeamId,
        card.battingTeamName(),
        card.battingTeamShortName(),
        card.bowlingTeamId(),
        card.bowlingTeamName(),
        card.bowlingTeamShortName(),
        card.totalRuns(),
        card.totalWickets(),
        card.overs(),
        card.balls(),
        card.totalDisplay(),
        card.extras(),
        batters,
        yetToBat,
        card.fallOfWickets(),
        card.bowlers(),
        card.inningsTitle());
  }

  private void appendCreaseBatterIfMissing(
      MatchEntity match,
      List<BatterScorecardRow> batters,
      Set<Long> seen,
      Long playerId,
      String name,
      CricketMatchState state,
      Long battingTeamId) {
    if (playerId == null || seen.contains(playerId)) {
      return;
    }
    Set<Long> xiIds = playingXiIds(match.getId(), battingTeamId);
    boolean onCrease =
        playerId.equals(state.getStrikerId()) || playerId.equals(state.getNonStrikerId());
    if (!xiIds.isEmpty() && !xiIds.contains(playerId) && !onCrease) {
      return;
    }
    CricketMatchState.PlayerInningsStats stats = lookupPlayerStats(state, playerId);
    String resolvedName =
        name != null
            ? name
            : stats != null && stats.getName() != null
                ? stats.getName()
                : playerName(playerId);
    int runs =
        stats != null
            ? stats.getRuns()
            : playerId.equals(state.getStrikerId())
                ? state.getStrikerRuns()
                : playerId.equals(state.getNonStrikerId()) ? state.getNonStrikerRuns() : 0;
    int balls =
        stats != null
            ? stats.getBalls()
            : playerId.equals(state.getStrikerId())
                ? state.getStrikerBalls()
                : playerId.equals(state.getNonStrikerId()) ? state.getNonStrikerBalls() : 0;
    int fours = stats != null ? stats.getFours() : 0;
    int sixes = stats != null ? stats.getSixes() : 0;
    boolean out = stats != null && stats.isOut();
    String dismissal =
        stats != null && (stats.getBalls() > 0 || stats.isOut())
            ? formatDismissal(stats)
            : null;
    seen.add(playerId);
    batters.add(
        new BatterScorecardRow(
            playerId,
            resolvedName,
            CricketNameUtils.shortName(resolvedName),
            runs,
            balls,
            fours,
            sixes,
            CricketNameUtils.strikeRate(runs, balls),
            dismissal,
            out));
  }

  private static CricketMatchState.PlayerInningsStats lookupPlayerStats(
      CricketMatchState state, Long playerId) {
    if (state == null || playerId == null || state.getPlayerStats() == null) {
      return null;
    }
    CricketMatchState.PlayerInningsStats stats = state.getPlayerStats().get(playerId);
    if (stats != null) {
      return stats;
    }
    for (Map.Entry<Long, CricketMatchState.PlayerInningsStats> e : state.getPlayerStats().entrySet()) {
      if (e.getKey() != null && e.getKey().equals(playerId)) {
        return e.getValue();
      }
    }
    return null;
  }

  private String formatDismissal(CricketMatchState.PlayerInningsStats s) {
    return CricketDismissalUtils.formatDismissal(s, (id, stored) -> playerName(id));
  }

  String teamName(Long teamId) {
    return teamRepository.findById(teamId).map(TeamEntity::getName).orElse("Team");
  }

  String teamShortName(Long teamId) {
    return teamRepository
        .findById(teamId)
        .map(t -> t.getShortName() != null ? t.getShortName() : CricketNameUtils.shortName(t.getName()))
        .orElse("TBD");
  }

  String playerName(Long playerId) {
    return playerRepository.findById(playerId).map(PlayerEntity::getName).orElse("Player");
  }

  List<String> squadNames(Long tournamentId, Long teamId) {
    return playerService.lineupNamesForTeam(teamId);
  }

  private static final class InningsTracker {
    private final int inningsNumber;
    private final String inningsTitle;
    private final Long battingTeamId;
    private final Long bowlingTeamId;
    private final Long tournamentId;
    private final Map<Long, CricketMatchState.PlayerInningsStats> statsBaseline;
    private final LinkedHashSet<Long> battingOrder = new LinkedHashSet<>();
    private final List<FallOfWicketRow> fallOfWickets = new ArrayList<>();
    private int wides;
    private int legByes;
    private int byes;
    private int noBalls;
    private int penalties;

    InningsTracker(
        JsonNode inningsStart,
        Long tournamentId,
        String eventType,
        Map<Long, CricketMatchState.PlayerInningsStats> statsBaseline) {
      if ("superover.start".equals(eventType)) {
        int soNum = Math.max(1, inningsStart.path("superOverNumber").asInt(1));
        int soHalf = Math.max(1, inningsStart.path("superOverHalf").asInt(1));
        this.inningsNumber = 100 + soNum * 2 + soHalf;
        this.inningsTitle =
            "Super over"
                + (soNum > 1 ? " " + soNum : "")
                + " · "
                + (soHalf == 1 ? "1st" : "2nd")
                + " innings";
      } else {
        this.inningsNumber = inningsStart.path("inningsNumber").asInt(1);
        this.inningsTitle = null;
      }
      this.battingTeamId = inningsStart.path("battingTeamId").asLong();
      this.bowlingTeamId = inningsStart.path("bowlingTeamId").asLong();
      this.tournamentId = tournamentId;
      this.statsBaseline = statsBaseline == null ? Map.of() : copyStatsMap(statsBaseline);
      battingOrder.add(inningsStart.path("strikerId").asLong());
      battingOrder.add(inningsStart.path("nonStrikerId").asLong());
    }

    void recordBall(JsonNode payload, CricketMatchState state) {
      String extraType = payload.path("extras").path("type").asText("NONE");
      int extraRuns = payload.path("extras").path("runs").asInt(0);
      switch (extraType) {
        case "WIDE" -> wides += Math.max(extraRuns, 1);
        case "LEG_BYE" -> legByes += extraRuns;
        case "BYE" -> byes += extraRuns;
        case "NO_BALL" -> noBalls += Math.max(extraRuns, 1);
        case "PENALTY" -> penalties += Math.max(extraRuns, 1);
        default -> {}
      }

      JsonNode wicketNode = payload.get("wicket");
      if (wicketNode != null && !wicketNode.isNull()) {
        String wicketType = wicketNode.path("type").asText("CAUGHT");
        if (!"RETIRED_HURT".equals(wicketType)) {
          Long outId =
              payload.has("wicketPlayerOutId")
                  ? payload.get("wicketPlayerOutId").asLong()
                  : state.getStrikerId();
          CricketMatchState.PlayerInningsStats outStats = state.getPlayerStats().get(outId);
          String outName =
              outStats != null && outStats.getName() != null
                  ? outStats.getName()
                  : payload.has("wicketPlayerOutName")
                      ? payload.get("wicketPlayerOutName").asText()
                      : "Batter";
          fallOfWickets.add(
              new FallOfWicketRow(
                  state.getRuns(),
                  state.getWickets(),
                  CricketNameUtils.shortName(outName),
                  CricketNameUtils.formatOvers(state.getOvers(), state.getBalls()),
                  state.getRuns()
                      + "/"
                      + state.getWickets()
                      + " ("
                      + CricketNameUtils.shortName(outName)
                      + ", "
                      + CricketNameUtils.formatOvers(state.getOvers(), state.getBalls())
                      + " ov)"));
        }
      }

      if (payload.has("newBatsmanId")) {
        battingOrder.add(payload.get("newBatsmanId").asLong());
      }
    }

    void recordReplacement(JsonNode payload) {
      if (payload.has("newBatsmanId")) {
        battingOrder.add(payload.get("newBatsmanId").asLong());
      }
    }

    InningsSnapshot snapshot(CricketMatchState state) {
      return new InningsSnapshot(
          inningsNumber,
          inningsTitle,
          battingTeamId,
          bowlingTeamId,
          tournamentId,
          new LinkedHashSet<>(battingOrder),
          new ArrayList<>(fallOfWickets),
          wides,
          legByes,
          byes,
          noBalls,
          penalties,
          state.getRuns(),
          state.getWickets(),
          state.getOvers(),
          state.getBalls(),
          diffStats(statsBaseline, copyStatsMap(state.getPlayerStats()), battingOrder));
    }

    private static Map<Long, CricketMatchState.PlayerInningsStats> copyStatsMap(
        Map<Long, CricketMatchState.PlayerInningsStats> source) {
      Map<Long, CricketMatchState.PlayerInningsStats> copy = new LinkedHashMap<>();
      source.forEach((id, s) -> copy.put(id, cloneStats(s)));
      return copy;
    }

    private static Map<Long, CricketMatchState.PlayerInningsStats> diffStats(
        Map<Long, CricketMatchState.PlayerInningsStats> baseline,
        Map<Long, CricketMatchState.PlayerInningsStats> end,
        LinkedHashSet<Long> battingOrder) {
      Map<Long, CricketMatchState.PlayerInningsStats> result = new LinkedHashMap<>();
      for (Map.Entry<Long, CricketMatchState.PlayerInningsStats> e : end.entrySet()) {
        Long id = e.getKey();
        CricketMatchState.PlayerInningsStats endStats = e.getValue();
        CricketMatchState.PlayerInningsStats base = baseline.get(id);
        CricketMatchState.PlayerInningsStats d = cloneStats(endStats);
        if (base != null) {
          d.setRuns(Math.max(0, endStats.getRuns() - base.getRuns()));
          d.setBalls(Math.max(0, endStats.getBalls() - base.getBalls()));
          d.setFours(Math.max(0, endStats.getFours() - base.getFours()));
          d.setSixes(Math.max(0, endStats.getSixes() - base.getSixes()));
          d.setWickets(Math.max(0, endStats.getWickets() - base.getWickets()));
          d.setBallsBowled(Math.max(0, endStats.getBallsBowled() - base.getBallsBowled()));
          d.setRunsConceded(Math.max(0, endStats.getRunsConceded() - base.getRunsConceded()));
          if (!endStats.isOut()) {
            d.setOut(false);
            d.setWicketType(null);
            d.setRetiredHurt(false);
          }
        }
        if (d.getBalls() > 0
            || d.getBallsBowled() > 0
            || d.isOut()
            || battingOrder.contains(id)) {
          result.put(id, d);
        }
      }
      for (Long id : battingOrder) {
        if (result.containsKey(id)) {
          continue;
        }
        CricketMatchState.PlayerInningsStats endStats = end.get(id);
        if (endStats != null) {
          CricketMatchState.PlayerInningsStats d = cloneStats(endStats);
          CricketMatchState.PlayerInningsStats base = baseline.get(id);
          if (base != null) {
            d.setRuns(Math.max(0, endStats.getRuns() - base.getRuns()));
            d.setBalls(Math.max(0, endStats.getBalls() - base.getBalls()));
            d.setFours(Math.max(0, endStats.getFours() - base.getFours()));
            d.setSixes(Math.max(0, endStats.getSixes() - base.getSixes()));
            if (!endStats.isOut()) {
              d.setOut(false);
              d.setWicketType(null);
              d.setRetiredHurt(false);
            }
          }
          result.put(id, d);
        }
      }
      return result;
    }
  }

  private static final class InningsSnapshot {
    private final int inningsNumber;
    private final String inningsTitle;
    private final Long battingTeamId;
    private final Long bowlingTeamId;
    private final Long tournamentId;
    private final LinkedHashSet<Long> battingOrder;
    private final List<FallOfWicketRow> fallOfWickets;
    private final int wides;
    private final int legByes;
    private final int byes;
    private final int noBalls;
    private final int penalties;
    private final int totalRuns;
    private final int totalWickets;
    private final int overs;
    private final int balls;
    private final Map<Long, CricketMatchState.PlayerInningsStats> playerStats;

    InningsSnapshot(
        int inningsNumber,
        String inningsTitle,
        Long battingTeamId,
        Long bowlingTeamId,
        Long tournamentId,
        LinkedHashSet<Long> battingOrder,
        List<FallOfWicketRow> fallOfWickets,
        int wides,
        int legByes,
        int byes,
        int noBalls,
        int penalties,
        int totalRuns,
        int totalWickets,
        int overs,
        int balls,
        Map<Long, CricketMatchState.PlayerInningsStats> playerStats) {
      this.inningsNumber = inningsNumber;
      this.inningsTitle = inningsTitle;
      this.battingTeamId = battingTeamId;
      this.bowlingTeamId = bowlingTeamId;
      this.tournamentId = tournamentId;
      this.battingOrder = battingOrder;
      this.fallOfWickets = fallOfWickets;
      this.wides = wides;
      this.legByes = legByes;
      this.byes = byes;
      this.noBalls = noBalls;
      this.penalties = penalties;
      this.totalRuns = totalRuns;
      this.totalWickets = totalWickets;
      this.overs = overs;
      this.balls = balls;
      this.playerStats = playerStats;
    }

    int inningsNumber() {
      return inningsNumber;
    }

    Long battingTeamId() {
      return battingTeamId;
    }

    InningsScorecard toInningsScorecard(
        ScorecardService svc, MatchEntity match, Long innings1BattingTeamId) {
      Long resolvedBattingTeamId = battingTeamId;
      Long resolvedBowlingTeamId = bowlingTeamId;
      if (inningsNumber == 2
          && innings1BattingTeamId != null
          && resolvedBattingTeamId != null
          && resolvedBattingTeamId.equals(innings1BattingTeamId)) {
        resolvedBattingTeamId = otherTeamId(match, innings1BattingTeamId);
        resolvedBowlingTeamId = innings1BattingTeamId;
      }
      int extrasTotal = wides + legByes + byes + noBalls + penalties;
      Set<Long> battingSquadIds = svc.squadPlayerIds(resolvedBattingTeamId);
      Set<Long> battingXiIds = svc.playingXiIds(match.getId(), resolvedBattingTeamId);
      Set<Long> bowlingSquadIds = svc.squadPlayerIds(resolvedBowlingTeamId);
      List<BatterScorecardRow> batters = new ArrayList<>();
      Set<Long> seen = new LinkedHashSet<>();
      for (Long playerId : battingOrder) {
        CricketMatchState.PlayerInningsStats s = playerStats.get(playerId);
        String name =
            s != null && s.getName() != null ? s.getName() : svc.playerName(playerId);
        int runs = s != null ? s.getRuns() : 0;
        int balls = s != null ? s.getBalls() : 0;
        int fours = s != null ? s.getFours() : 0;
        int sixes = s != null ? s.getSixes() : 0;
        boolean out = s != null && s.isOut();
        String dismissal =
            s != null && (s.getBalls() > 0 || s.isOut())
                ? svc.formatDismissal(s)
                : out ? svc.formatDismissal(s) : null;
        seen.add(playerId);
        batters.add(
            new BatterScorecardRow(
                playerId,
                name,
                CricketNameUtils.shortName(name),
                runs,
                balls,
                fours,
                sixes,
                CricketNameUtils.strikeRate(runs, balls),
                dismissal,
                out));
      }
      for (Map.Entry<Long, CricketMatchState.PlayerInningsStats> e : playerStats.entrySet()) {
        if (battingOrder.contains(e.getKey())) {
          continue;
        }
        CricketMatchState.PlayerInningsStats s = e.getValue();
        if (!battingXiIds.isEmpty()
            && !battingXiIds.contains(e.getKey())
            && !battingOrder.contains(e.getKey())) {
          continue;
        }
        if (!battingSquadIds.isEmpty() && !battingSquadIds.contains(e.getKey())) {
          continue;
        }
        if (s.getBalls() <= 0 && !s.isOut()) {
          continue;
        }
        if (seen.contains(e.getKey())) {
          continue;
        }
        seen.add(e.getKey());
        String name = s.getName() != null ? s.getName() : svc.playerName(e.getKey());
        batters.add(
            new BatterScorecardRow(
                e.getKey(),
                name,
                CricketNameUtils.shortName(name),
                s.getRuns(),
                s.getBalls(),
                s.getFours(),
                s.getSixes(),
                CricketNameUtils.strikeRate(s.getRuns(), s.getBalls()),
                svc.formatDismissal(s),
                s.isOut()));
      }

      List<String> yetToBat = svc.yetToBatFromPlayingXi(match, resolvedBattingTeamId, batters);

      List<BowlerScorecardRow> bowlers = new ArrayList<>();
      for (CricketMatchState.PlayerInningsStats s : playerStats.values()) {
        if (s.getBallsBowled() <= 0) {
          continue;
        }
        if (!bowlingSquadIds.isEmpty() && !bowlingSquadIds.contains(s.getPlayerId())) {
          continue;
        }
        String name = s.getName() != null ? s.getName() : svc.playerName(s.getPlayerId());
        bowlers.add(
            new BowlerScorecardRow(
                s.getPlayerId(),
                name,
                CricketNameUtils.shortName(name),
                CricketNameUtils.formatOversFromBalls(s.getBallsBowled()),
                0,
                s.getRunsConceded(),
                s.getWickets(),
                CricketNameUtils.economy(s.getRunsConceded(), s.getBallsBowled())));
      }
      bowlers.sort(
          (a, b) -> {
            int oa = parseOvers(a.overs());
            int ob = parseOvers(b.overs());
            return Integer.compare(oa, ob);
          });

      String extrasDetail = buildExtrasDetail(wides, legByes, byes, noBalls, penalties);
      String totalDisplay =
          totalRuns + "/" + totalWickets + " (" + CricketNameUtils.formatOvers(overs, balls) + " ov)";

      return new InningsScorecard(
          inningsNumber,
          resolvedBattingTeamId,
          svc.teamName(resolvedBattingTeamId),
          svc.teamShortName(resolvedBattingTeamId),
          resolvedBowlingTeamId,
          svc.teamName(resolvedBowlingTeamId),
          svc.teamShortName(resolvedBowlingTeamId),
          totalRuns,
          totalWickets,
          overs,
          balls,
          totalDisplay,
          new ExtrasBreakdown(extrasTotal, wides, legByes, byes, noBalls, penalties, extrasDetail),
          batters,
          yetToBat,
          fallOfWickets,
          bowlers,
          inningsTitle);
    }

    private static int parseOvers(String overs) {
      String[] p = overs.split("\\.");
      return Integer.parseInt(p[0]) * 6 + (p.length > 1 ? Integer.parseInt(p[1]) : 0);
    }

    private static String buildExtrasDetail(int w, int lb, int b, int nb, int pen) {
      List<String> parts = new ArrayList<>();
      if (w > 0) {
        parts.add("W " + w);
      }
      if (lb > 0) {
        parts.add("LB " + lb);
      }
      if (b > 0) {
        parts.add("B " + b);
      }
      if (nb > 0) {
        parts.add("NB " + nb);
      }
      if (pen > 0) {
        parts.add("Pen " + pen);
      }
      return parts.isEmpty() ? "" : String.join(", ", parts);
    }
  }
}
