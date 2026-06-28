package com.sportrealm.dto;

import java.math.BigDecimal;

public record StandingRow(
    int position,
    Long teamId,
    String teamName,
    String shortName,
    int played,
    int won,
    int lost,
    int tied,
    int noResult,
    int points,
    BigDecimal nrr) {}
