package com.sportrealm.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEventEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.dto.BallFeedEntry;
import com.sportrealm.dto.BallFeedResponse;
import com.sportrealm.dto.OverFeedBlock;
import com.sportrealm.repository.MatchEventRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.sport.cricket.CricketScoringEngine;
import com.sportrealm.sport.cricket.CricketScoringEngine.ScoringException;
import com.sportrealm.util.BallFeedEntryBuilder;
import com.sportrealm.util.CricketBallLabelUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class BallFeedService {

  private final MatchEventRepository eventRepository;
  private final CricketScoringEngine engine;
  private final TeamRepository teamRepository;

  public BallFeedService(
      MatchEventRepository eventRepository,
      CricketScoringEngine engine,
      TeamRepository teamRepository) {
    this.eventRepository = eventRepository;
    this.engine = engine;
    this.teamRepository = teamRepository;
  }

  public BallFeedResponse getBallFeed(
      MatchEntity match, int innings, int page, int size, boolean latest) {
    int safeInnings = innings == 2 ? 2 : 1;
    int safeSize = Math.min(Math.max(size, 1), 20);
    int safePage = Math.max(page, 0);

    List<MatchEventEntity> events =
        eventRepository.findByMatchIdOrderBySequenceNumAsc(match.getId());
    if (events.isEmpty()) {
      return emptyFeed(safeInnings, safePage, safeSize);
    }

    InningsPageResult result;
    try {
      result = collectInningsPage(match, safeInnings, events, safePage, safeSize, latest);
    } catch (ScoringException e) {
      return emptyFeed(safeInnings, safePage, safeSize);
    }
    if (result == null) {
      return emptyFeed(safeInnings, safePage, safeSize);
    }

    return new BallFeedResponse(
        safeInnings,
        result.battingTeamId(),
        teamName(result.battingTeamId()),
        result.page(),
        safeSize,
        result.totalOvers(),
        result.totalPages(),
        result.latestSequence(),
        result.hasMoreBefore(),
        result.overs());
  }

  private InningsPageResult collectInningsPage(
      MatchEntity match,
      int targetInnings,
      List<MatchEventEntity> events,
      int page,
      int size,
      boolean latest)
      throws ScoringException {
    int currentInnings = 0;
    Long innings1BattingTeamId = null;
    Long battingTeamId = null;
    int legalBalls = 0;
    int currentOverIndex = 0;
    int currentOverRuns = 0;
    long latestSequence = 0;
    List<BallFeedEntry> currentOverBalls = new ArrayList<>();

    int fromOverIndex = latest ? -1 : page * size;
    int toOverIndex = latest ? -1 : fromOverIndex + size;
    List<OverFeedBlock> pageOvers = latest ? null : new ArrayList<>();
    Deque<OverFeedBlock> latestWindow = latest ? new ArrayDeque<>(size) : null;
    int totalOvers = 0;

    for (MatchEventEntity event : events) {
      JsonNode payload = engine.parsePayload(event.getPayloadJson());
      if ("innings.start".equals(event.getEventType())) {
        totalOvers +=
            flushOverForPage(
                currentOverIndex,
                currentOverRuns,
                currentOverBalls,
                fromOverIndex,
                toOverIndex,
                pageOvers,
                latestWindow,
                size);
        currentOverBalls = new ArrayList<>();
        currentOverRuns = 0;
        currentOverIndex = 0;
        legalBalls = 0;
        currentInnings = payload.get("inningsNumber").asInt();
        if (currentInnings == 1) {
          innings1BattingTeamId = payload.get("battingTeamId").asLong();
        }
        if (currentInnings == targetInnings) {
          battingTeamId = payload.get("battingTeamId").asLong();
          if (currentInnings == 2
              && innings1BattingTeamId != null
              && battingTeamId.equals(innings1BattingTeamId)) {
            battingTeamId =
                battingTeamId.equals(match.getHomeTeamId())
                    ? match.getAwayTeamId()
                    : match.getHomeTeamId();
          }
        }
      } else if (("ball.bowled".equals(event.getEventType())
              || "batsman.retire".equals(event.getEventType()))
          && currentInnings == targetInnings) {
        BallFeedEntry entry =
            BallFeedEntryBuilder.fromEvent(payload, event.getSequenceNum(), event.getEventType());
        boolean isLegal = entry.legalDelivery();

        int overIdx = legalBalls / 6;
        if (overIdx > currentOverIndex) {
          totalOvers +=
              flushOverForPage(
                  currentOverIndex,
                  currentOverRuns,
                  currentOverBalls,
                  fromOverIndex,
                  toOverIndex,
                  pageOvers,
                  latestWindow,
                  size);
          currentOverBalls = new ArrayList<>();
          currentOverRuns = 0;
          currentOverIndex = overIdx;
        }

        currentOverBalls.add(entry);
        currentOverRuns += entry.totalRuns();
        latestSequence = event.getSequenceNum();
        if (isLegal) {
          legalBalls++;
        }
      }
    }

    if (currentInnings == targetInnings && !currentOverBalls.isEmpty()) {
      totalOvers +=
          flushOverForPage(
              currentOverIndex,
              currentOverRuns,
              currentOverBalls,
              fromOverIndex,
              toOverIndex,
              pageOvers,
              latestWindow,
              size);
    }

    if (battingTeamId == null) {
      if (targetInnings == 2 && innings1BattingTeamId != null) {
        battingTeamId =
            innings1BattingTeamId.equals(match.getHomeTeamId())
                ? match.getAwayTeamId()
                : match.getHomeTeamId();
      } else if (targetInnings == 1 && match.getTossWinnerTeamId() != null) {
        return null;
      } else {
        return null;
      }
    }

    List<OverFeedBlock> overs;
    int resolvedPage;
    if (latest) {
      overs = latestWindow == null ? List.of() : new ArrayList<>(latestWindow);
      int totalPages = totalOvers == 0 ? 0 : (int) Math.ceil(totalOvers / (double) size);
      resolvedPage = totalPages == 0 ? 0 : totalPages - 1;
    } else {
      overs = pageOvers == null ? List.of() : pageOvers;
      int totalPages = totalOvers == 0 ? 0 : (int) Math.ceil(totalOvers / (double) size);
      resolvedPage = totalPages == 0 ? 0 : Math.min(page, totalPages - 1);
    }

    int totalPages = totalOvers == 0 ? 0 : (int) Math.ceil(totalOvers / (double) size);
    boolean hasMoreBefore = resolvedPage > 0;

    return new InningsPageResult(
        battingTeamId, overs, totalOvers, totalPages, resolvedPage, latestSequence, hasMoreBefore);
  }

  private int flushOverForPage(
      int overIndex,
      int runsInOver,
      List<BallFeedEntry> balls,
      int fromOverIndex,
      int toOverIndex,
      List<OverFeedBlock> pageOvers,
      Deque<OverFeedBlock> latestWindow,
      int windowSize) {
    if (balls.isEmpty()) {
      return 0;
    }
    OverFeedBlock block = new OverFeedBlock(overIndex + 1, runsInOver, List.copyOf(balls));
    if (latestWindow != null) {
      if (latestWindow.size() >= windowSize) {
        latestWindow.removeFirst();
      }
      latestWindow.addLast(block);
    } else if (overIndex >= fromOverIndex && overIndex < toOverIndex) {
      pageOvers.add(block);
    }
    return 1;
  }

  private BallFeedResponse emptyFeed(int innings, int page, int size) {
    return new BallFeedResponse(
        innings, null, null, page, size, 0, 0, 0, false, Collections.emptyList());
  }

  private String teamName(Long teamId) {
    if (teamId == null) {
      return null;
    }
    return teamRepository.findById(teamId).map(TeamEntity::getName).orElse(null);
  }

  private record InningsPageResult(
      Long battingTeamId,
      List<OverFeedBlock> overs,
      int totalOvers,
      int totalPages,
      int page,
      long latestSequence,
      boolean hasMoreBefore) {}
}
