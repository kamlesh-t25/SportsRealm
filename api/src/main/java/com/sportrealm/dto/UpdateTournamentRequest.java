package com.sportrealm.dto;

import com.sportrealm.domain.BallType;
import java.time.LocalDate;

public record UpdateTournamentRequest(
    String name,
    String venue,
    LocalDate startDate,
    LocalDate endDate,
    Integer oversPerInnings,
    Boolean superOverOnTie,
    BallType ballType) {}
