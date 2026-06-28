package com.sportrealm.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SlugUtilsTest {

  @Test
  void slugifyNormalizesText() {
    assertEquals("inter-hostel-t20-2026", SlugUtils.slugify("Inter-hostel T20 2026"));
  }

  @Test
  void uniqueTournamentSlugPrefixesOrgAndDedupes() {
    Set<String> taken = new HashSet<>();
    taken.add("demo-cricket-weekend-blast");

    String slug =
        SlugUtils.uniqueTournamentSlug(
            "demo-cricket", "Weekend Blast", taken::contains);

    assertEquals("demo-cricket-weekend-blast-2", slug);
  }

  @Test
  void uniqueTournamentSlugReturnsBaseWhenFree() {
    String slug =
        SlugUtils.uniqueTournamentSlug("my-club", "Summer Cup", s -> false);
    assertEquals("my-club-summer-cup", slug);
  }

  @Test
  void uniqueTournamentSlugRespectsMaxLength() {
    String longName = "a".repeat(120);
    String slug = SlugUtils.uniqueTournamentSlug("org", longName, s -> false);
    assertTrue(slug.length() <= 100);
    assertTrue(slug.startsWith("org-"));
  }
}
