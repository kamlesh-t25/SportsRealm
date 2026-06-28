package com.sportrealm.dto;

import java.time.Instant;

public record PlayerAwardRow(
    Long matchId,
    String tournamentName,
    String matchLabel,
    String resultText,
    Instant awardedAt) {}
