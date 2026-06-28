package com.sportrealm.util;

public final class CricketNameUtils {

  private CricketNameUtils() {}

  /** e.g. "Sumant Gill" → "S. Gill", "Mohammad Siraj" → "M. Siraj" */
  public static String shortName(String fullName) {
    if (fullName == null || fullName.isBlank()) {
      return "—";
    }
    String trimmed = fullName.trim();
    String[] parts = trimmed.split("\\s+");
    if (parts.length == 1) {
      return parts[0];
    }
    char initial = Character.toUpperCase(parts[0].charAt(0));
    String surname = parts[parts.length - 1];
    return initial + ". " + surname;
  }

  public static String formatOvers(int overs, int balls) {
    return overs + "." + balls;
  }

  public static String formatOversFromBalls(int legalBalls) {
    if (legalBalls <= 0) {
      return "0.0";
    }
    return (legalBalls / 6) + "." + (legalBalls % 6);
  }

  public static Double strikeRate(int runs, int balls) {
    if (balls <= 0) {
      return null;
    }
    return Math.round(runs * 1000.0 / balls) / 10.0;
  }

  public static Double economy(int runsConceded, int ballsBowled) {
    if (ballsBowled <= 0) {
      return null;
    }
    return Math.round(runsConceded * 60.0 / ballsBowled) / 10.0;
  }
}
