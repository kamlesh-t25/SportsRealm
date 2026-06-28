package com.sportrealm.dto;

import com.sportrealm.domain.BallType;
import com.sportrealm.domain.MatchKind;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import java.time.Instant;
import java.util.List;

public record MatchResponse(
    Long id,
    Long tournamentId,
    MatchKind matchKind,
    BallType ballType,
    BallType effectiveBallType,
    Long homeTeamId,
    String homeTeamName,
    Long awayTeamId,
    String awayTeamName,
    String round,
    String groupName,
    int matchNumber,
    Instant scheduledAt,
    String venue,
    MatchStatus status,
    Long motmPlayerId,
    String motmPlayerName,
    List<MatchScorerResponse> scorers,
    boolean canManageScorer,
    boolean canScore,
    PlayingXiStatusResponse playingXi) {}
