package com.sportrealm.dto;

import java.time.Instant;
import jakarta.validation.constraints.Size;

public record RescheduleMatchRequest(Instant scheduledAt, @Size(max = 255) String venue) {}
