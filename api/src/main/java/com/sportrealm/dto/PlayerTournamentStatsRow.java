package com.sportrealm.dto;

public record PlayerTournamentStatsRow(
    Long tournamentId,
    String tournamentName,
    String tournamentSlug,
    int matchesPlayed,
    int runs,
    int wickets,
    int fours,
    int sixes,
    int catches,
    int stumpings,
    int runOuts) {}
