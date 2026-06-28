package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record SetPlayingXiRequest(
    @NotNull Long teamId, @NotNull @Size(min = 11, max = 11) List<Long> playerIds) {}
