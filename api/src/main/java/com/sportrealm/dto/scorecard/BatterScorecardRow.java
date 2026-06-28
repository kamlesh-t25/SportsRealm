package com.sportrealm.dto.scorecard;

public record BatterScorecardRow(
    Long playerId,
    String name,
    String shortName,
    int runs,
    int balls,
    int fours,
    int sixes,
    Double strikeRate,
    String dismissal,
    boolean out) {}
