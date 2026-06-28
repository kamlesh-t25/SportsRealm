package com.sportrealm.dto;

import com.sportrealm.domain.BallType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CreateQuickMatchRequest(
    @NotNull Long homeTeamId,
    @NotNull Long awayTeamId,
    @Min(1) @Max(50) int oversPerInnings,
    @NotNull BallType ballType,
    String venue,
    String scorerEmail) {}
