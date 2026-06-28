package com.sportrealm.dto;

import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.domain.BallType;
import com.sportrealm.domain.TournamentKind;
import java.time.LocalDate;

public record TournamentResponse(
    Long id,
    Long orgId,
    String name,
    String slug,
    TournamentStatus status,
    TournamentKind kind,
    BallType ballType,
    int oversPerInnings,
    int tiePoints,
    boolean superOverOnTie,
    String venue,
    LocalDate startDate,
    LocalDate endDate,
    FixturePlanDto fixturePlan) {}
