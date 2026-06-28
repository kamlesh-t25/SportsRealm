package com.sportrealm.dto;

public record PublishChecklistItem(
    String id, String label, boolean done, String hint, String actionPath, boolean required) {}
