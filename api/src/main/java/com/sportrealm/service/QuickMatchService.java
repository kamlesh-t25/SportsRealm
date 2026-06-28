package com.sportrealm.service;

import com.sportrealm.domain.BallType;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.domain.MatchKind;
import com.sportrealm.domain.TeamMemberStatus;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentSquadEntity;
import com.sportrealm.domain.TournamentTeamEntity;
import com.sportrealm.dto.CreateQuickMatchRequest;
import com.sportrealm.dto.MatchResponse;
import com.sportrealm.dto.PlayerResponse;
import com.sportrealm.dto.ScorerCandidateResponse;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.TeamMemberRepository;
import com.sportrealm.repository.TournamentSquadRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import com.sportrealm.repository.UserRepository;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class QuickMatchService {

  private final FriendlyPoolService friendlyPoolService;
  private final MatchRepository matchRepository;
  private final TournamentRepository tournamentRepository;
  private final TournamentTeamRepository tournamentTeamRepository;
  private final TournamentSquadRepository squadRepository;
  private final TeamMemberRepository teamMemberRepository;
  private final UserRepository userRepository;
  private final PlayerService playerService;
  private final MatchService matchService;

  public QuickMatchService(
      FriendlyPoolService friendlyPoolService,
      MatchRepository matchRepository,
      TournamentRepository tournamentRepository,
      TournamentTeamRepository tournamentTeamRepository,
      TournamentSquadRepository squadRepository,
      TeamMemberRepository teamMemberRepository,
      UserRepository userRepository,
      PlayerService playerService,
      MatchService matchService) {
    this.friendlyPoolService = friendlyPoolService;
    this.matchRepository = matchRepository;
    this.tournamentRepository = tournamentRepository;
    this.tournamentTeamRepository = tournamentTeamRepository;
    this.squadRepository = squadRepository;
    this.teamMemberRepository = teamMemberRepository;
    this.userRepository = userRepository;
    this.playerService = playerService;
    this.matchService = matchService;
  }

  @Transactional
  public MatchResponse create(Long userId, CreateQuickMatchRequest request) {
    if (userId == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in required");
    }
    if (request.homeTeamId().equals(request.awayTeamId())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Home and away must differ");
    }
    requireTeamMember(request.homeTeamId(), request.awayTeamId(), userId);

    TournamentEntity pool = friendlyPoolService.requireFriendlyPool();
    if (request.oversPerInnings() > 0 && pool.getOversPerInnings() != request.oversPerInnings()) {
      pool.setOversPerInnings(request.oversPerInnings());
      tournamentRepository.save(pool);
    }

    ensureRegisteredWithSquad(pool.getId(), request.homeTeamId());
    ensureRegisteredWithSquad(pool.getId(), request.awayTeamId());

    MatchEntity match = new MatchEntity();
    match.setTournamentId(pool.getId());
    match.setMatchKind(MatchKind.FRIENDLY);
    match.setBallType(request.ballType());
    match.setHomeTeamId(request.homeTeamId());
    match.setAwayTeamId(request.awayTeamId());
    match.setRound("Friendly");
    match.setMatchNumber(nextMatchNumber(pool.getId()));
    match.setStatus(MatchStatus.SCHEDULED);
    if (request.venue() != null && !request.venue().isBlank()) {
      match.setVenue(request.venue().trim());
    }
    matchRepository.save(match);

    Long scorerUserId = resolveScorerUserId(request, userId);
    matchService.setScorer(match, scorerUserId);
    return matchService.toResponse(match, userId);
  }

  @Transactional
  public MatchResponse updateBallType(Long matchId, Long userId, BallType ballType) {
    MatchEntity match =
        matchRepository
            .findById(matchId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
    if (match.getMatchKind() != MatchKind.FRIENDLY) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Ball type can only be changed on friendly matches");
    }
    if (match.getStatus() != MatchStatus.SCHEDULED) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Ball type can only be changed before the match starts");
    }
    if (match.getFinalizedAt() != null) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Cannot change ball type after result is confirmed");
    }
    matchService.requireScheduleAccessForMatch(match, userId);
    match.setBallType(ballType);
    matchRepository.save(match);
    return matchService.toResponse(match, userId);
  }

  public List<ScorerCandidateResponse> searchScorerCandidates(String query) {
    String q = query == null ? "" : query.trim();
    if (q.length() < 2) {
      return List.of();
    }
    return userRepository.searchByEmailOrDisplayName(q, PageRequest.of(0, 10)).stream()
        .map(u -> new ScorerCandidateResponse(u.getId(), u.getEmail(), u.getDisplayName()))
        .toList();
  }

  private Long resolveScorerUserId(CreateQuickMatchRequest request, Long creatorUserId) {
    if (request.scorerEmail() == null || request.scorerEmail().isBlank()) {
      return creatorUserId;
    }
    return userRepository
        .findByEmailIgnoreCase(request.scorerEmail().trim())
        .map(u -> u.getId())
        .orElseThrow(
            () ->
                new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No login account for scorer: " + request.scorerEmail().trim()));
  }

  private void requireTeamMember(Long homeTeamId, Long awayTeamId, Long userId) {
    boolean onHome =
        teamMemberRepository
            .findByTeamIdAndUserId(homeTeamId, userId)
            .filter(m -> m.getStatus() == TeamMemberStatus.ACTIVE)
            .isPresent();
    boolean onAway =
        teamMemberRepository
            .findByTeamIdAndUserId(awayTeamId, userId)
            .filter(m -> m.getStatus() == TeamMemberStatus.ACTIVE)
            .isPresent();
    if (!onHome && !onAway) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN,
          "You must be an active member of at least one of the two teams to start this match");
    }
  }

  private void ensureRegisteredWithSquad(Long tournamentId, Long teamId) {
    if (!tournamentTeamRepository.existsByTournamentIdAndTeamId(tournamentId, teamId)) {
      TournamentTeamEntity tt = new TournamentTeamEntity();
      tt.setTournamentId(tournamentId);
      tt.setTeamId(teamId);
      tournamentTeamRepository.save(tt);
    }
    for (PlayerResponse player : playerService.lineupFromTeamMembers(teamId)) {
      if (squadRepository.existsByTournamentIdAndTeamIdAndPlayerId(
          tournamentId, teamId, player.id())) {
        continue;
      }
      TournamentSquadEntity squad = new TournamentSquadEntity();
      squad.setTournamentId(tournamentId);
      squad.setTeamId(teamId);
      squad.setPlayerId(player.id());
      squadRepository.save(squad);
    }
  }

  private int nextMatchNumber(Long tournamentId) {
    return matchRepository.findByTournamentIdOrderByMatchNumberAsc(tournamentId).stream()
            .mapToInt(MatchEntity::getMatchNumber)
            .max()
            .orElse(0)
        + 1;
  }
}
