package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;

public record AssignScorerRequest(@NotNull Long userId) {}
