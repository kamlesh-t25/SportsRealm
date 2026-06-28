package com.sportrealm.dto;

import java.math.BigDecimal;

public record PlayerBallTypeStatsDto(
    String ballType,
    int matchesPlayed,
    int matchesWon,
    int matchesLost,
    int matchesTied,
    int runs,
    int ballsFaced,
    int fours,
    int sixes,
    int dismissals,
    int highestScore,
    int wickets,
    int ballsBowled,
    int runsConceded,
    String bestBowling,
    int catches,
    int stumpings,
    int runOuts,
    int matchesAsCaptain,
    int tossesWonAsCaptain,
    int matchesWonAsCaptain,
    BigDecimal battingAverage,
    BigDecimal strikeRate,
    BigDecimal economy,
    BigDecimal bowlingAverage) {}
