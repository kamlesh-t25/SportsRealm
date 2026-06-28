package com.sportrealm.dto;

public record UserLookupResponse(
    Long userId, String email, String displayName, String avatarUrl, Long playerId, String playerName) {}
