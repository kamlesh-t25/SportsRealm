package com.sportrealm.dto;

import jakarta.validation.constraints.NotNull;

public record BallRequest(
    int runsOffBat,
    @NotNull ExtraDto extras,
    boolean isLegalDelivery,
    WicketDto wicket,
    Long wicketPlayerOutId,
    Long newBatsmanId,
    String newBatsmanName,
    Long bowlerId,
    String bowlerName,
    String clientEventId) {

  public record ExtraDto(String type, int runs) {}

  public record WicketDto(String type, Long fielderId, String fielderName) {}
}
