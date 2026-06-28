package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;

public record BowlerSelectRequest(@NotNull Long bowlerId, String bowlerName) {}
