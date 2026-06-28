package com.sportrealm.util;

/** Group-stage sizing rules shared by team assignment and fixture generation. */
public final class GroupCountUtils {

  public static final int MAX_GROUPS_CAP = 4;
  public static final int MIN_TEAMS_PER_GROUP = 2;

  private GroupCountUtils() {}

  /**
   * Maximum groups allowed for {@code teamCount} teams. Each group needs at least two teams for
   * round-robin, capped at {@link #MAX_GROUPS_CAP}.
   */
  public static int maxAllowedGroups(int teamCount) {
    if (teamCount < MIN_TEAMS_PER_GROUP) {
      return 1;
    }
    return Math.min(MAX_GROUPS_CAP, teamCount / MIN_TEAMS_PER_GROUP);
  }

  /** Suggested group count when the organizer leaves group count on Auto. */
  public static int idealGroupCount(int teamCount) {
    if (teamCount < 4) {
      return 1;
    }
    if (teamCount <= 8) {
      return 2;
    }
    if (teamCount <= 12) {
      return 3;
    }
    return MAX_GROUPS_CAP;
  }

  /**
   * Effective group count for {@code teamCount} teams. {@code configured <= 0} means Auto
   * (ideal count, capped by {@link #maxAllowedGroups(int)}).
   */
  public static int resolveGroupCount(int teamCount, int configured) {
    if (teamCount < MIN_TEAMS_PER_GROUP) {
      return 1;
    }
    int maxAllowed = maxAllowedGroups(teamCount);
    if (configured <= 0) {
      return Math.min(idealGroupCount(teamCount), maxAllowed);
    }
    return Math.min(Math.max(1, configured), maxAllowed);
  }

  /** Smallest group size when {@code teamCount} teams are split across {@code groupCount} groups. */
  public static int minTeamsPerGroup(int teamCount, int groupCount) {
    int groups = resolveGroupCount(teamCount, groupCount);
    if (groups < 1) {
      return teamCount;
    }
    return teamCount / groups;
  }

  /** Max teams that can advance from each group without exceeding the smallest group. */
  public static int maxAdvancePerGroup(int teamCount, int groupCount) {
    return Math.max(1, minTeamsPerGroup(teamCount, groupCount));
  }

  public static boolean isConfiguredGroupCountValid(int teamCount, int configured) {
    if (configured <= 0) {
      return true;
    }
    return configured >= 1 && configured <= maxAllowedGroups(teamCount);
  }
}
