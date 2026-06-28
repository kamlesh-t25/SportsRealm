package com.sportrealm.util;

/** URL-safe slug helpers for organizations and tournaments. */
public final class SlugUtils {

  private static final int MAX_SLUG_LENGTH = 100;

  private SlugUtils() {}

  /** Lowercase hyphenated slug from arbitrary text. */
  public static String slugify(String text) {
    if (text == null || text.isBlank()) {
      return "";
    }
    return text.trim()
        .toLowerCase()
        .replaceAll("[^a-z0-9]+", "-")
        .replaceAll("-{2,}", "-")
        .replaceAll("^-|-$", "");
  }

  /**
   * Builds a tournament slug scoped to the organization: {@code {orgSlug}-{nameSlug}}. Appends
   * {@code -2}, {@code -3}, … until {@code isTaken} returns false.
   */
  public static String uniqueTournamentSlug(
      String orgSlug, String tournamentName, java.util.function.Predicate<String> isTaken) {
    String orgPart = slugify(orgSlug);
    String namePart = slugify(tournamentName);
    String base =
        !orgPart.isBlank() && !namePart.isBlank()
            ? orgPart + "-" + namePart
            : !namePart.isBlank()
                ? namePart
                : !orgPart.isBlank() ? orgPart + "-tournament" : "tournament";
    base = trimToMax(base, MAX_SLUG_LENGTH);

    String candidate = base;
    int suffix = 2;
    while (isTaken.test(candidate)) {
      String tail = "-" + suffix;
      candidate = trimToMax(base, MAX_SLUG_LENGTH - tail.length()) + tail;
      suffix++;
    }
    return candidate;
  }

  static String trimToMax(String value, int maxLen) {
    if (value.length() <= maxLen) {
      return value;
    }
    String trimmed = value.substring(0, maxLen);
    if (trimmed.endsWith("-")) {
      return trimmed.substring(0, trimmed.length() - 1);
    }
    return trimmed;
  }
}
