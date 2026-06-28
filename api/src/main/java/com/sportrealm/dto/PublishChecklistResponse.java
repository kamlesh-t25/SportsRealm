package com.sportrealm.dto;

import java.util.List;

public record PublishChecklistResponse(
    List<PublishChecklistItem> items, boolean readyToPublish, int completedCount, int totalCount) {}
