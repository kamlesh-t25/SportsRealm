package com.sportrealm.dto;

public record SquadPlayerResponse(
    Long id,
    String name,
    String shortName,
    String primaryRole,
    String primaryRoleLabel,
    String bowlingStyle) {}
