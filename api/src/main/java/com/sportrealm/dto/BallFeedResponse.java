package com.sportrealm.dto;

import java.util.List;

public record BallFeedResponse(
    int innings,
    Long battingTeamId,
    String battingTeamName,
    int page,
    int size,
    int totalOvers,
    int totalPages,
    long latestSequence,
    boolean hasMoreBefore,
    List<OverFeedBlock> overs) {}
