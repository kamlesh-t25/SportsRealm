package com.sportrealm.dto;

import com.sportrealm.domain.BallType;
import com.sportrealm.domain.TournamentKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CreateTournamentRequest(
    @NotBlank @Size(max = 200) String name,
    int oversPerInnings,
    String venue,
    LocalDate startDate,
    LocalDate endDate,
    /** If false, league/group ties share tiePoints; knockouts always use super over. */
    Boolean superOverOnTie,
    BallType ballType) {}
