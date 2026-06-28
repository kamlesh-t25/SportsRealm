package com.sportrealm.dto;

import java.time.Instant;

public record PlayerRecentFormRow(
    Long matchId,
    String label,
    String tournamentName,
    String resultText,
    int runs,
    int ballsFaced,
    int ballsBowled,
    int wickets,
    int catches,
    int stumpings,
    int runOuts,
    String dismissal,
    Instant playedAt) {}
