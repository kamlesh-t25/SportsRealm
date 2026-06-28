package com.sportrealm.dto;

import jakarta.validation.constraints.Size;

public record MatchAbandonRequest(@Size(max = 200) String reason) {}
