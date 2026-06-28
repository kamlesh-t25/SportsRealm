package com.sportrealm.dto;

import java.util.List;

public record OverFeedBlock(int overNumber, int runsInOver, List<BallFeedEntry> balls) {}
