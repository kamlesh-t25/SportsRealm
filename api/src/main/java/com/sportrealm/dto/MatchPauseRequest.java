package com.sportrealm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MatchPauseRequest(@NotBlank @Size(max = 200) String reason) {}
