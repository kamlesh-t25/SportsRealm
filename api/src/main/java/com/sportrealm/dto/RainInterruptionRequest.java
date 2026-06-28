package com.sportrealm.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RainInterruptionRequest(
    @NotNull @Min(1) @Max(50) Integer reducedOvers,
    @Size(max = 500) String note) {}
