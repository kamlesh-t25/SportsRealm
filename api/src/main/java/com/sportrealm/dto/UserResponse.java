package com.sportrealm.dto;

public record UserResponse(
    Long id, String email, String displayName, String authProvider, String avatarUrl,
    boolean emailVerified) {}
