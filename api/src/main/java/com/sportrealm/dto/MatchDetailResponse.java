package com.sportrealm.dto;

import com.sportrealm.domain.BallType;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import com.sportrealm.dto.scorecard.ScorecardResponse;
import com.sportrealm.sport.cricket.CricketMatchState;
import java.time.Instant;
import java.util.List;

public record MatchDetailResponse(
    Long id,
    Long tournamentId,
    String tournamentName,
    String tournamentSlug,
    int matchNumber,
    int totalMatchesInTournament,
    String formatLabel,
    int oversPerInnings,
    Instant scheduledAt,
    String venue,
    BallType effectiveBallType,
    MatchStatus status,
    TeamSide homeTeam,
    TeamSide awayTeam,
    String tossLine,
    String resultText,
    String statusLine,
    Long motmPlayerId,
    String motmPlayerName,
    List<MatchScorerResponse> scorers,
    CricketMatchState liveState,
    ScorecardResponse scorecard,
    MatchSquadResponse homeSquad,
    MatchSquadResponse awaySquad,
    List<MatchMvpRow> matchMvp,
    boolean tournamentPublished) {

  public record TeamSide(
      Long id,
      String name,
      String shortName,
      String logoUrl,
      String scoreText,
      boolean battingFirst) {}
}
