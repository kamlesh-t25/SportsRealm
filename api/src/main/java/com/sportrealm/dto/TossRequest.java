package com.sportrealm.dto;

import com.sportrealm.domain.MatchEntity.TossChoice;
import jakarta.validation.constraints.NotNull;

public record TossRequest(@NotNull Long winnerTeamId, @NotNull TossChoice elected) {}
