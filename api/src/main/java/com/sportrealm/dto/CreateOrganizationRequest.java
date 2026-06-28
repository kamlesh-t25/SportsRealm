package com.sportrealm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateOrganizationRequest(
    @NotBlank @Size(max = 200) String name,
    @Size(max = 100) String slug,
    @Size(max = 500) String description) {}
