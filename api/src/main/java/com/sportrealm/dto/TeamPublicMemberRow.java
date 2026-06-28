package com.sportrealm.dto;

public record TeamPublicMemberRow(
    Long playerId,
    String name,
    String avatarUrl,
    String primaryRoleLabel,
    String teamRole) {}
