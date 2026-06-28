package com.sportrealm.dto.scorecard;

import java.util.List;

public record InningsScorecard(
    int inningsNumber,
    Long battingTeamId,
    String battingTeamName,
    String battingTeamShortName,
    Long bowlingTeamId,
    String bowlingTeamName,
    String bowlingTeamShortName,
    int totalRuns,
    int totalWickets,
    int overs,
    int balls,
    String totalDisplay,
    ExtrasBreakdown extras,
    List<BatterScorecardRow> batters,
    List<String> yetToBat,
    List<FallOfWicketRow> fallOfWickets,
    List<BowlerScorecardRow> bowlers,
    String inningsTitle) {}
