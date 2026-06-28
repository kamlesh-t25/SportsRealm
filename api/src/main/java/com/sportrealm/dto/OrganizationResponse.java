package com.sportrealm.dto;

public record OrganizationResponse(
    Long id, String name, String slug, String description, Long ownerId, String myRole) {}
