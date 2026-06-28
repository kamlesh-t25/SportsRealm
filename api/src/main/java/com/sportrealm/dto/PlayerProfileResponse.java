package com.sportrealm.dto;

import java.util.List;

public record PlayerProfileResponse(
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
    String bowlingStyleLabel,
    boolean canEdit,
    boolean canClaim,
    PlayerCareerStatsDto stats,
    List<PlayerBallTypeStatsDto> statsByBallType) {}
