package com.sportrealm.dto;

public record RegisteredTeamResponse(
    Long teamId,
    String name,
    String shortName,
    String logoUrl,
    String groupName) {}
