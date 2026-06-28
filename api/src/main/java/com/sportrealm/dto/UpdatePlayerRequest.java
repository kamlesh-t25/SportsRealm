package com.sportrealm.dto;

public record UpdatePlayerRequest(
    String linkUserEmail,
    String primaryRole,
    String battingHand,
    String bowlingStyle) {}
