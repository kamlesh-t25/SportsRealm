package com.sportrealm.dto;

public record ScoreEditRequest(
    Integer innings1Runs,
    Integer innings1Wickets,
    Integer innings1Overs,
    Integer innings1Balls,
    Integer innings2Runs,
    Integer innings2Wickets,
    Integer innings2Overs,
    Integer innings2Balls) {}
