package com.sportrealm.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GroupCountUtilsTest {

  @Test
  void maxAllowedGroups_requiresAtLeastTwoTeamsPerGroup() {
    assertEquals(1, GroupCountUtils.maxAllowedGroups(1));
    assertEquals(1, GroupCountUtils.maxAllowedGroups(2));
    assertEquals(1, GroupCountUtils.maxAllowedGroups(3));
    assertEquals(2, GroupCountUtils.maxAllowedGroups(4));
    assertEquals(2, GroupCountUtils.maxAllowedGroups(5));
    assertEquals(3, GroupCountUtils.maxAllowedGroups(6));
    assertEquals(4, GroupCountUtils.maxAllowedGroups(8));
    assertEquals(4, GroupCountUtils.maxAllowedGroups(10));
  }

  @Test
  void resolveGroupCount_clampsConfiguredToMaxAllowed() {
    assertEquals(2, GroupCountUtils.resolveGroupCount(5, 4));
    assertEquals(1, GroupCountUtils.resolveGroupCount(3, 2));
    assertEquals(2, GroupCountUtils.resolveGroupCount(8, 0));
  }

  @Test
  void maxAdvancePerGroup_followsSmallestGroupSize() {
    assertEquals(2, GroupCountUtils.maxAdvancePerGroup(7, 3));
    assertEquals(3, GroupCountUtils.maxAdvancePerGroup(7, 2));
  }

  @Test
  void isConfiguredGroupCountValid() {
    assertTrue(GroupCountUtils.isConfiguredGroupCountValid(5, 2));
    assertTrue(GroupCountUtils.isConfiguredGroupCountValid(5, 0));
    assertFalse(GroupCountUtils.isConfiguredGroupCountValid(5, 3));
  }
}
