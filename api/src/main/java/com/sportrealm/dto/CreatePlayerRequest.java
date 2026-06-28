package com.sportrealm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreatePlayerRequest(
    @NotBlank @Size(max = 200) String name,
    @Size(max = 320) String linkUserEmail,
    @Size(max = 50) String primaryRole,
    @Size(max = 50) String battingHand,
    @Size(max = 50) String bowlingStyle) {}
