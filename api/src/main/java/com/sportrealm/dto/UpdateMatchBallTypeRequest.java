package com.sportrealm.dto;

import com.sportrealm.domain.BallType;
import jakarta.validation.constraints.NotNull;

public record UpdateMatchBallTypeRequest(@NotNull BallType ballType) {}
