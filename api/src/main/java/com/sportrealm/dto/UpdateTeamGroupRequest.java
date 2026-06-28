package com.sportrealm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateTeamGroupRequest(@NotBlank @Size(max = 50) String groupName) {}
