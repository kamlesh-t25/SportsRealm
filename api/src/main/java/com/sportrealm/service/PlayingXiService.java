package com.sportrealm.service;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.MatchPlayingXiEntity;
import com.sportrealm.dto.PlayingXiStatusResponse;
import com.sportrealm.dto.SetPlayingXiRequest;
import com.sportrealm.repository.MatchPlayingXiRepository;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.sport.cricket.CricketMatchState;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PlayingXiService {

  public static final int XI_SIZE = 11;

  private final MatchPlayingXiRepository xiRepository;
  private final MatchRepository matchRepository;
  private final PlayerService playerService;

  public PlayingXiService(
      MatchPlayingXiRepository xiRepository,
      MatchRepository matchRepository,
      PlayerService playerService) {
    this.xiRepository = xiRepository;
    this.matchRepository = matchRepository;
    this.playerService = playerService;
  }

  public PlayingXiStatusResponse getStatus(Long matchId) {
    MatchEntity match = requireMatch(matchId);
    return buildStatus(match);
  }

  @Transactional
  public PlayingXiStatusResponse save(Long matchId, SetPlayingXiRequest request, CricketMatchState state) {
    MatchEntity match = requireMatch(matchId);
    ensureEditable(match, state);

    Long teamId = request.teamId();
    if (!teamId.equals(match.getHomeTeamId()) && !teamId.equals(match.getAwayTeamId())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Team is not in this match");
    }

    List<Long> playerIds = request.playerIds();
    if (playerIds.size() != XI_SIZE) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Playing XI must contain exactly " + XI_SIZE + " players");
    }
    Set<Long> unique = new HashSet<>(playerIds);
    if (unique.size() != XI_SIZE) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Playing XI must not contain duplicate players");
    }

    Set<Long> squadIds =
        new HashSet<>(
            playerService.lineupFromTeamMembers(teamId).stream()
                .map(p -> p.id())
                .toList());
    for (Long playerId : playerIds) {
      if (!squadIds.contains(playerId)) {
        throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST, "Player " + playerId + " is not in the team squad");
      }
    }
    validateNoOverlapWithOtherTeam(match, teamId, playerIds);

    xiRepository.deleteByMatchIdAndTeamId(matchId, teamId);
    Instant now = Instant.now();
    for (Long playerId : playerIds) {
      MatchPlayingXiEntity row = new MatchPlayingXiEntity();
      row.setMatchId(matchId);
      row.setTeamId(teamId);
      row.setPlayerId(playerId);
      row.setConfirmedAt(now);
      xiRepository.save(row);
    }

    return buildStatus(match);
  }

  public void requireReadyForToss(Long matchId) {
    PlayingXiStatusResponse status = getStatus(matchId);
    if (!status.readyForToss()) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Both teams must confirm their playing XI (11 players each) before the toss");
    }
  }

  public void requireInPlayingXi(Long matchId, Long teamId, Long playerId, String role) {
    if (!isInPlayingXi(matchId, teamId, playerId)) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, role + " must be selected from the playing XI");
    }
  }

  /** Innings openers and opening bowler must come from the confirmed playing XI. */
  public void requirePlayingXiMember(Long matchId, Long teamId, Long playerId, String role) {
    requireOnSquad(teamId, playerId);
    requireInPlayingXi(matchId, teamId, playerId, role);
  }

  /**
   * Replacement batters may be from the playing XI or any squad member not in the XI (injury
   * substitute).
   */
  public void requireEligibleReplacementBatsman(Long matchId, Long teamId, Long playerId) {
    requireOnSquad(teamId, playerId);
    if (isInPlayingXi(matchId, teamId, playerId)) {
      return;
    }
    // Squad substitute — allowed only when not in the playing XI.
  }

  /** Bowler changes remain restricted to the playing XI. */
  public void requirePlayingXiBowler(Long matchId, Long teamId, Long playerId) {
    requirePlayingXiMember(matchId, teamId, playerId, "Bowler");
  }

  public boolean isInPlayingXi(Long matchId, Long teamId, Long playerId) {
    return xiRepository.findByMatchIdAndTeamIdOrderByPlayerIdAsc(matchId, teamId).stream()
        .anyMatch(row -> row.getPlayerId().equals(playerId));
  }

  public List<Long> playerIdsForTeam(Long matchId, Long teamId) {
    return xiRepository.findByMatchIdAndTeamIdOrderByPlayerIdAsc(matchId, teamId).stream()
        .map(MatchPlayingXiEntity::getPlayerId)
        .toList();
  }

  private void requireOnSquad(Long teamId, Long playerId) {
    boolean onSquad =
        playerService.lineupFromTeamMembers(teamId).stream()
            .anyMatch(p -> p.id().equals(playerId));
    if (!onSquad) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Player is not in the team squad");
    }
  }

  private void ensureEditable(MatchEntity match, CricketMatchState state) {
    if (match.getStatus() != MatchStatus.SCHEDULED) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Playing XI can only be set before the match goes live");
    }
    if (state != null && state.getTossWinnerTeamId() != null) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Playing XI is locked after the toss");
    }
  }

  private PlayingXiStatusResponse buildStatus(MatchEntity match) {
    List<Long> homeIds = playerIdsForTeam(match.getId(), match.getHomeTeamId());
    List<Long> awayIds = playerIdsForTeam(match.getId(), match.getAwayTeamId());
    boolean homeConfirmed = homeIds.size() == XI_SIZE;
    boolean awayConfirmed = awayIds.size() == XI_SIZE;
    return new PlayingXiStatusResponse(
        homeIds, awayIds, homeConfirmed, awayConfirmed, homeConfirmed && awayConfirmed);
  }

  private void validateNoOverlapWithOtherTeam(MatchEntity match, Long teamId, List<Long> playerIds) {
    Long otherTeamId =
        teamId.equals(match.getHomeTeamId()) ? match.getAwayTeamId() : match.getHomeTeamId();
    Set<Long> otherTeamXi = new HashSet<>(playerIdsForTeam(match.getId(), otherTeamId));
    if (otherTeamXi.isEmpty()) {
      return;
    }
    for (Long playerId : playerIds) {
      if (otherTeamXi.contains(playerId)) {
        String name = playerService.lineupFromTeamMembers(teamId).stream()
            .filter(p -> p.id().equals(playerId))
            .map(p -> p.name())
            .findFirst()
            .orElse("Player " + playerId);
        throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            name + " is already in the other team's playing XI for this match");
      }
    }
  }

  private MatchEntity requireMatch(Long matchId) {
    return matchRepository
        .findById(matchId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
  }
}
