package com.sportrealm.dto;

import java.time.Instant;

public record ProposedMatchDto(
    Long homeTeamId,
    String homeTeamName,
    Long awayTeamId,
    String awayTeamName,
    String round,
    String groupName,
    int matchNumber,
    Instant scheduledAt,
    String venue) {}
