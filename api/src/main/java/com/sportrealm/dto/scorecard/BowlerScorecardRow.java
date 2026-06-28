package com.sportrealm.dto.scorecard;

public record BowlerScorecardRow(
    Long playerId,
    String name,
    String shortName,
    String overs,
    int maidens,
    int runs,
    int wickets,
    Double economy) {}
