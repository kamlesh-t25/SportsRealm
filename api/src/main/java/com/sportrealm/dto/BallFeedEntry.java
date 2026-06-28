package com.sportrealm.dto;

public record BallFeedEntry(
    String label,
    String variant,
    int runsOffBat,
    int extraRuns,
    int totalRuns,
    String extraType,
    boolean wicket,
    boolean legalDelivery,
    long sequenceNum) {}
