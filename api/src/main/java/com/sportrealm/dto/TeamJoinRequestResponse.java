package com.sportrealm.dto;

import java.time.Instant;

public record TeamJoinRequestResponse(
    Long teamId,
    String teamName,
    String teamShortName,
    String teamLogoUrl,
    Long userId,
    String displayName,
    String email,
    String avatarUrl,
    String primaryRole,
    String primaryRoleLabel,
    String bowlingStyle,
    Instant requestedAt) {}
