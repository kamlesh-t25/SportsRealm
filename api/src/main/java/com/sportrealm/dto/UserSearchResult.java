package com.sportrealm.dto;

public record UserSearchResult(
    Long id,
    String email,
    String displayName,
    String avatarUrl,
    String primaryRole,
    String primaryRoleLabel,
    String bowlingStyle) {}
