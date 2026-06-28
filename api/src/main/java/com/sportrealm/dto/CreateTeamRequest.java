package com.sportrealm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateTeamRequest(
    @NotBlank @Size(max = 200) String name,
    @Size(max = 10) String shortName,
    String joinPolicy,
    @Size(max = 2048) String logoUrl) {}
