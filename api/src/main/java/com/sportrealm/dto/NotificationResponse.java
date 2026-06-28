package com.sportrealm.dto;

import java.time.Instant;

public record NotificationResponse(
    Long id, String type, String title, String body, String linkPath, boolean read, Instant createdAt) {}
