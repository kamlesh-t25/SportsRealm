package com.sportrealm.dto;

import java.time.Instant;

public record TeamMemberResponse(
    Long userId,
    Long playerId,
    String displayName,
    String email,
    String avatarUrl,
    String status,
    String role,
    String primaryRole,
    String primaryRoleLabel,
    String bowlingStyle,
    Instant requestedAt) {}
