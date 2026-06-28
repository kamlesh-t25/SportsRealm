package com.sportrealm.dto;

import java.util.List;

public record FixturePreviewResponse(
    String format, int matchCount, List<ProposedMatchDto> matches) {}
