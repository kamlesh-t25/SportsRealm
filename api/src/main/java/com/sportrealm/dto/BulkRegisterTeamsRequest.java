package com.sportrealm.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record BulkRegisterTeamsRequest(@NotEmpty List<Long> teamIds) {}
