package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record SuperOverStartRequest(
    @NotNull Long battingTeamId,
    @NotNull Long bowlingTeamId,
    @NotNull Long strikerId,
    String strikerName,
    @NotNull Long nonStrikerId,
    String nonStrikerName,
    @NotNull Long bowlerId,
    String bowlerName,
    /** ICC: three nominated batters for this super over innings. */
    @NotNull @Size(min = 3, max = 3) List<Long> nominatedBatsmanIds) {}
