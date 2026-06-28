package com.sportrealm.dto;

import java.util.ArrayList;
import java.util.List;

/** Stored as JSON on the tournament; drives fixture generation and scheduling. */
public class FixturePlanDto {

  public static final String SINGLE_ROUND_ROBIN = "SINGLE_ROUND_ROBIN";
  public static final String GROUP_ROUND_ROBIN = "GROUP_ROUND_ROBIN";
  public static final String KNOCKOUT = "KNOCKOUT";
  public static final String GROUP_THEN_KNOCKOUT = "GROUP_THEN_KNOCKOUT";
  public static final String MANUAL = "MANUAL";

  private String format = SINGLE_ROUND_ROBIN;
  private boolean autoSchedule = false;
  private int matchesPerDay = 2;
  /** Local time on each match day, e.g. 10:00 */
  private String defaultStartTime = "10:00";
  /** Minutes between consecutive matches on the same day */
  private int matchSpacingMinutes = 180;
  private List<String> venues = new ArrayList<>();
  /** Teams advancing per group when using group + knockout (future) */
  private int advancePerGroup = 2;
  /** Number of groups (2–4). 0 = auto from registered team count. */
  private int groupCount = 0;

  public String getFormat() {
    return format;
  }

  public void setFormat(String format) {
    this.format = format;
  }

  public boolean isAutoSchedule() {
    return autoSchedule;
  }

  public void setAutoSchedule(boolean autoSchedule) {
    this.autoSchedule = autoSchedule;
  }

  public int getMatchesPerDay() {
    return matchesPerDay;
  }

  public void setMatchesPerDay(int matchesPerDay) {
    this.matchesPerDay = matchesPerDay;
  }

  public String getDefaultStartTime() {
    return defaultStartTime;
  }

  public void setDefaultStartTime(String defaultStartTime) {
    this.defaultStartTime = defaultStartTime;
  }

  public int getMatchSpacingMinutes() {
    return matchSpacingMinutes;
  }

  public void setMatchSpacingMinutes(int matchSpacingMinutes) {
    this.matchSpacingMinutes = matchSpacingMinutes;
  }

  public List<String> getVenues() {
    return venues;
  }

  public void setVenues(List<String> venues) {
    this.venues = venues != null ? venues : new ArrayList<>();
  }

  public int getAdvancePerGroup() {
    return advancePerGroup;
  }

  public void setAdvancePerGroup(int advancePerGroup) {
    this.advancePerGroup = advancePerGroup;
  }

  public int getGroupCount() {
    return groupCount;
  }

  public void setGroupCount(int groupCount) {
    this.groupCount = groupCount;
  }
}
