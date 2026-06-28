package com.sportrealm.dto;

import java.util.List;

public record TeamPublicProfileResponse(
    Long id,
    String name,
    String shortName,
    String logoUrl,
    long memberCount,
    List<TeamPublicMemberRow> members) {}
