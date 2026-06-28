package com.sportrealm.dto;

import com.sportrealm.domain.MatchEntity.MatchStatus;
import java.time.Instant;

public record MatchSummaryResponse(
    Long id,
    Long tournamentId,
    String tournamentName,
    String tournamentSlug,
    Long homeTeamId,
    String homeTeamName,
    String homeTeamShortName,
    String homeTeamLogoUrl,
    String homeScoreText,
    Long awayTeamId,
    String awayTeamName,
    String awayTeamShortName,
    String awayTeamLogoUrl,
    String awayScoreText,
    String round,
    int matchNumber,
    MatchStatus status,
    Instant scheduledAt,
    String venue,
    int oversPerInnings,
    String formatLabel,
    String statusLine,
    String resultText) {}
