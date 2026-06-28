package com.sportrealm.dto;

/** Optional overrides when generating; null fields use saved fixture plan. */
public record GenerateFixturesRequest(
    String format,
    Boolean autoSchedule,
    Boolean replaceExisting) {}
