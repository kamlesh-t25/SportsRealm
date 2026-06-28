package com.sportrealm.dto;

public record TeamResponse(
    Long id,
    Long orgId,
    String name,
    String shortName,
    Long createdByUserId,
    String joinPolicy,
    long memberCount,
    String myStatus,
    boolean isCaptain,
    String logoUrl) {}
