package com.sportrealm.dto;

public record MatchMvpRow(
    int rank,
    Long playerId,
    String playerName,
    String playerShortName,
    Long teamId,
    String teamName,
    String teamShortName,
    int mvpPoints,
    int runs,
    int balls,
    int wickets,
    int ballsBowled,
    boolean winningTeam) {}
