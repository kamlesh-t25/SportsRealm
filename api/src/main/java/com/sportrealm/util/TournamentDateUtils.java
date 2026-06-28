package com.sportrealm.util;

import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class TournamentDateUtils {

  private TournamentDateUtils() {}

  public static void validate(LocalDate startDate, LocalDate endDate) {
    if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "End date must be on or after the start date");
    }
  }

  public static void validateRequired(LocalDate startDate, LocalDate endDate) {
    if (startDate == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date is required");
    }
    if (endDate == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date is required");
    }
    validate(startDate, endDate);
  }
}
