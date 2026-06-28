package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;

public record ManOfTheMatchRequest(@NotNull Long playerId) {}
