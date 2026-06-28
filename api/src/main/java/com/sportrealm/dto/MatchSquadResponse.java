package com.sportrealm.dto;

import java.util.List;

public record MatchSquadResponse(
    Long teamId, String teamName, String teamShortName, List<SquadPlayerResponse> players) {}
