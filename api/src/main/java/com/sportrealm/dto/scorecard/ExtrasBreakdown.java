package com.sportrealm.dto.scorecard;

public record ExtrasBreakdown(
    int total, int wides, int legByes, int byes, int noBalls, int penalties, String detailLine) {}
