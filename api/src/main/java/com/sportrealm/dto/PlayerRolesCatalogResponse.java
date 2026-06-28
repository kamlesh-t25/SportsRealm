package com.sportrealm.dto;

import java.util.List;
import java.util.Map;

public record PlayerRolesCatalogResponse(
    Map<String, List<PlayerRoleOptionDto>> categories) {}
