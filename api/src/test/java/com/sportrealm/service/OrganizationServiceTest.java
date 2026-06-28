package com.sportrealm.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.sportrealm.domain.OrganizationEntity;
import com.sportrealm.domain.OrganizationMemberEntity;
import com.sportrealm.domain.OrganizationMemberEntity.OrgRole;
import com.sportrealm.repository.OrganizationMemberRepository;
import com.sportrealm.repository.OrganizationRepository;
import com.sportrealm.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrganizationServiceTest {

  @Mock private OrganizationRepository organizationRepository;
  @Mock private OrganizationMemberRepository memberRepository;
  @Mock private UserRepository userRepository;

  @InjectMocks private OrganizationService organizationService;

  @Test
  void isAdmin_trueForOrganizationOwnerEvenWhenMemberRoleIsMember() {
    OrganizationEntity org = new OrganizationEntity();
    org.setId(1L);
    org.setOwnerId(42L);
    when(organizationRepository.findById(1L)).thenReturn(Optional.of(org));

    assertTrue(organizationService.isAdmin(1L, 42L));
  }

  @Test
  void requireAdmin_allowsOrganizationOwner() {
    OrganizationEntity org = new OrganizationEntity();
    org.setId(1L);
    org.setOwnerId(42L);
    when(organizationRepository.findById(1L)).thenReturn(Optional.of(org));

    assertDoesNotThrow(() -> organizationService.requireAdmin(1L, 42L));
  }

  @Test
  void isAdmin_trueForAdminMember() {
    OrganizationEntity org = new OrganizationEntity();
    org.setId(1L);
    org.setOwnerId(99L);
    OrganizationMemberEntity member = new OrganizationMemberEntity();
    member.setRole(OrgRole.ADMIN);
    when(organizationRepository.findById(1L)).thenReturn(Optional.of(org));
    when(memberRepository.findByOrgIdAndUserId(1L, 7L)).thenReturn(Optional.of(member));

    assertTrue(organizationService.isAdmin(1L, 7L));
  }
}
