package com.sportrealm.dto;

import jakarta.validation.constraints.Size;

public record UpdatePlayerProfileRequest(
    @Size(max = 50) String primaryRole,
    @Size(max = 50) String battingHand,
    @Size(max = 50) String bowlingStyle) {}
