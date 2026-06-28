package com.sportrealm.service;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.NotificationEntity;
import com.sportrealm.domain.TeamMemberEntity;
import com.sportrealm.domain.TeamMemberStatus;
import com.sportrealm.domain.UserEntity;
import com.sportrealm.dto.NotificationResponse;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.NotificationRepository;
import com.sportrealm.repository.TeamMemberRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.UserRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NotificationService {

  public static final String TYPE_MATCH_RESCHEDULED = "MATCH_RESCHEDULED";
  public static final String TYPE_SCORER_ASSIGNED = "SCORER_ASSIGNED";
  public static final String TYPE_KNOCKOUT_ADVANCED = "KNOCKOUT_ADVANCED";

  private static final DateTimeFormatter WHEN =
      DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.of("Asia/Kolkata"));

  private final NotificationRepository notificationRepository;
  private final TeamMemberRepository teamMemberRepository;
  private final TeamRepository teamRepository;
  private final UserRepository userRepository;
  private final MatchRepository matchRepository;

  public NotificationService(
      NotificationRepository notificationRepository,
      TeamMemberRepository teamMemberRepository,
      TeamRepository teamRepository,
      UserRepository userRepository,
      MatchRepository matchRepository) {
    this.notificationRepository = notificationRepository;
    this.teamMemberRepository = teamMemberRepository;
    this.teamRepository = teamRepository;
    this.userRepository = userRepository;
    this.matchRepository = matchRepository;
  }

  public List<NotificationResponse> listForUser(Long userId) {
    return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
        .map(this::toResponse)
        .toList();
  }

  public long unreadCount(Long userId) {
    return notificationRepository.countByUserIdAndReadFlagFalse(userId);
  }

  @Transactional
  public void markRead(Long userId, Long notificationId) {
    NotificationEntity n =
        notificationRepository
            .findById(notificationId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    if (!n.getUserId().equals(userId)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    n.setReadFlag(true);
  }

  @Transactional
  public void markAllRead(Long userId) {
    for (NotificationEntity n : notificationRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
      if (!n.isReadFlag()) {
        n.setReadFlag(true);
      }
    }
  }

  @Transactional
  public void notifyMatchRescheduled(MatchEntity match) {
    String home = teamName(match.getHomeTeamId());
    String away = teamName(match.getAwayTeamId());
    String when =
        match.getScheduledAt() != null ? WHEN.format(match.getScheduledAt()) : "TBD";
    String venue = match.getVenue() != null ? match.getVenue() : "TBD";
    String title = "Match rescheduled";
    String body =
        String.format("%s vs %s moved to %s at %s.", home, away, when, venue);
    String link = "/matches/" + match.getId();
    notifyTeamMembers(match.getHomeTeamId(), TYPE_MATCH_RESCHEDULED, title, body, link);
    notifyTeamMembers(match.getAwayTeamId(), TYPE_MATCH_RESCHEDULED, title, body, link);
  }

  @Transactional
  public void notifyScorerAssigned(MatchEntity match, Long scorerUserId) {
    String home = teamName(match.getHomeTeamId());
    String away = teamName(match.getAwayTeamId());
    String when =
        match.getScheduledAt() != null ? WHEN.format(match.getScheduledAt()) : "TBD";
    create(
        scorerUserId,
        TYPE_SCORER_ASSIGNED,
        "You are the scorer",
        String.format("Score %s vs %s (%s).", home, away, when),
        "/score/" + match.getId());
  }

  @Transactional
  public void notifyKnockoutAdvanced(MatchEntity nextMatch, String winnerName, String fromRound) {
    String title = "Knockout fixture updated";
    String body =
        String.format(
            "%s won their %s. Your team's %s match is ready — open the match page for details.",
            winnerName,
            fromRound != null ? fromRound : "match",
            nextMatch.getRound() != null ? nextMatch.getRound() : "knockout");
    String link = "/matches/" + nextMatch.getId();
    if (nextMatch.getHomeTeamId() != null) {
      notifyTeamMembers(nextMatch.getHomeTeamId(), TYPE_KNOCKOUT_ADVANCED, title, body, link);
    }
    if (nextMatch.getAwayTeamId() != null) {
      notifyTeamMembers(nextMatch.getAwayTeamId(), TYPE_KNOCKOUT_ADVANCED, title, body, link);
    }
  }

  private void notifyTeamMembers(
      Long teamId, String type, String title, String body, String linkPath) {
    if (teamId == null) {
      return;
    }
    Set<Long> userIds = new LinkedHashSet<>();
    teamRepository
        .findById(teamId)
        .ifPresent(t -> userIds.add(t.getCreatedByUserId()));
    teamMemberRepository.findByTeamIdAndStatusOrderByCreatedAtAsc(teamId, TeamMemberStatus.ACTIVE)
        .stream()
        .map(TeamMemberEntity::getUserId)
        .forEach(userIds::add);
    for (Long userId : userIds) {
      if (userId == null) {
        continue;
      }
      create(userId, type, title, body, linkPath);
    }
  }

  private void create(Long userId, String type, String title, String body, String linkPath) {
    NotificationEntity n = new NotificationEntity();
    n.setUserId(userId);
    n.setType(type);
    n.setTitle(title);
    n.setBody(body);
    n.setLinkPath(linkPath);
    n.setCreatedAt(Instant.now());
    notificationRepository.save(n);
  }

  private String teamName(Long teamId) {
    if (teamId == null) {
      return "TBD";
    }
    return teamRepository.findById(teamId).map(t -> t.getName()).orElse("Team");
  }

  private NotificationResponse toResponse(NotificationEntity n) {
    return new NotificationResponse(
        n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getLinkPath(), n.isReadFlag(), n.getCreatedAt());
  }
}
