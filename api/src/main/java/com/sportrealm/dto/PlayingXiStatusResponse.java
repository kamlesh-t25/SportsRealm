package com.sportrealm.dto;

import java.util.List;

public record PlayingXiStatusResponse(
    List<Long> homePlayerIds,
    List<Long> awayPlayerIds,
    boolean homeConfirmed,
    boolean awayConfirmed,
    boolean readyForToss) {}
