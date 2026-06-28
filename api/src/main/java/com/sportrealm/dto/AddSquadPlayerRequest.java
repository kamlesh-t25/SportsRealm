package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;

public record AddSquadPlayerRequest(@NotNull Long teamId, @NotNull Long playerId) {}
