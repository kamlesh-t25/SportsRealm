package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterTeamRequest(
    @NotNull Long teamId, @Size(max = 50) String groupName) {}
