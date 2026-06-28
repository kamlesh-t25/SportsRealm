package com.sportrealm.dto;

import jakarta.validation.constraints.NotBlank;

public record CelebrationPreviewRequest(
    @NotBlank String variant,
    String wicketType,
    String label,
    String previewId) {}
