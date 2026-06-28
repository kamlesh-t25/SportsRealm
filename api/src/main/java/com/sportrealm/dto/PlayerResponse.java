package com.sportrealm.dto;

public record PlayerResponse(
    Long id,
    Long orgId,
    String name,
    Long userId,
    String linkedEmail,
    String avatarUrl,
    String primaryRole,
    String primaryRoleLabel,
    String battingHand,
    String battingHandLabel,
    String bowlingStyle,
    String bowlingStyleLabel) {}
