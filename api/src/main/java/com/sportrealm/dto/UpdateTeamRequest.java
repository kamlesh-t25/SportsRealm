package com.sportrealm.dto;

import jakarta.validation.constraints.Size;

public record UpdateTeamRequest(
    @Size(max = 200) String name,
    @Size(max = 10) String shortName,
    @Size(max = 2048) String logoUrl) {}
