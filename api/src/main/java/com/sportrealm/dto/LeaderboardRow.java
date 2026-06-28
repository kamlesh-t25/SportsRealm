package com.sportrealm.dto;

public record LeaderboardRow(
    int position,
    Long playerId,
    String playerName,
    int runs,
    int balls,
    int wickets,
    int catches,
    int mvpPoints) {}
