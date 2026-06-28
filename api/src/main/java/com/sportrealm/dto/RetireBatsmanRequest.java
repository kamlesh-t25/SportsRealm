package com.sportrealm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RetireBatsmanRequest(
    @NotBlank String type,
    @NotNull Long wicketPlayerOutId,
    @NotNull Long newBatsmanId,
    String newBatsmanName,
    String clientEventId) {}
