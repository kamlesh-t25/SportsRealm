package com.sportrealm.dto;

import java.util.List;

public record GroupStandingsResponse(String groupName, List<StandingRow> standings) {}
