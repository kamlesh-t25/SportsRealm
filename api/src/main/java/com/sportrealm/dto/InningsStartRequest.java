package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;

public record InningsStartRequest(
    @NotNull Long battingTeamId,
    @NotNull Long bowlingTeamId,
    @NotNull Long strikerId,
    String strikerName,
    @NotNull Long nonStrikerId,
    String nonStrikerName,
    @NotNull Long bowlerId,
    String bowlerName) {}
