package com.sportrealm.dto;

import jakarta.validation.constraints.Size;

public record UpdateUserProfileRequest(
    @Size(max = 200) String displayName, @Size(max = 2048) String avatarUrl) {}
