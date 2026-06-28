package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record CreateMatchRequest(
    @NotNull Long homeTeamId,
    @NotNull Long awayTeamId,
    @Size(max = 50) String round,
    @Size(max = 50) String groupName,
    Integer matchNumber,
    Instant scheduledAt,
    @Size(max = 255) String venue) {}
