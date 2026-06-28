package com.sportrealm.service;

import com.sportrealm.domain.OrganizationEntity;
import com.sportrealm.domain.OrganizationMemberEntity;
import com.sportrealm.domain.OrganizationMemberEntity.OrgRole;
import com.sportrealm.dto.CreateOrganizationRequest;
import com.sportrealm.dto.OrganizationResponse;
import com.sportrealm.dto.OrgMemberSearchResult;
import com.sportrealm.domain.UserEntity;
import com.sportrealm.repository.OrganizationMemberRepository;
import com.sportrealm.repository.OrganizationRepository;
import com.sportrealm.repository.UserRepository;
import com.sportrealm.util.SlugUtils;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrganizationService {

  private final OrganizationRepository organizationRepository;
  private final OrganizationMemberRepository memberRepository;
  private final UserRepository userRepository;

  public OrganizationService(
      OrganizationRepository organizationRepository,
      OrganizationMemberRepository memberRepository,
      UserRepository userRepository) {
    this.organizationRepository = organizationRepository;
    this.memberRepository = memberRepository;
    this.userRepository = userRepository;
  }

  @Transactional
  public OrganizationResponse create(Long userId, CreateOrganizationRequest request) {
    String base = (request.slug() != null && !request.slug().isBlank())
        ? request.slug().trim().toLowerCase()
        : SlugUtils.slugify(request.name().trim());
    String slug = base;
    int suffix = 2;
    while (organizationRepository.existsBySlug(slug)) {
      slug = base + "-" + suffix++;
    }
    OrganizationEntity org = new OrganizationEntity();
    org.setName(request.name().trim());
    org.setSlug(slug);
    org.setDescription(request.description());
    org.setOwnerId(userId);
    organizationRepository.save(org);

    OrganizationMemberEntity member = new OrganizationMemberEntity();
    member.setOrgId(org.getId());
    member.setUserId(userId);
    member.setRole(OrgRole.OWNER);
    memberRepository.save(member);
    return toResponse(org, OrgRole.OWNER.name());
  }

  public List<OrganizationResponse> listForUser(Long userId) {
    return memberRepository.findByUserId(userId).stream()
        .map(m -> organizationRepository.findById(m.getOrgId()).orElseThrow())
        .filter(org -> !org.isSystemOrg())
        .map(
            org -> {
              OrganizationMemberEntity member =
                  memberRepository
                      .findByOrgIdAndUserId(org.getId(), userId)
                      .orElseThrow();
              String role =
                  org.getOwnerId().equals(userId) ? OrgRole.OWNER.name() : member.getRole().name();
              return toResponse(org, role);
            })
        .toList();
  }

  public OrganizationResponse get(Long orgId, Long userId) {
    OrganizationMemberEntity member = requireMemberEntity(orgId, userId);
    OrganizationEntity org = getOrg(orgId);
    String role =
        org.getOwnerId().equals(userId) ? OrgRole.OWNER.name() : member.getRole().name();
    return toResponse(org, role);
  }

  public void requireAdmin(Long orgId, Long userId) {
    if (userId == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in required");
    }
    OrganizationEntity org = getOrg(orgId);
    if (org.getOwnerId().equals(userId)) {
      return;
    }
    OrganizationMemberEntity member =
        memberRepository
            .findByOrgIdAndUserId(orgId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a member"));
    if (member.getRole() == OrgRole.MEMBER) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin access required");
    }
  }

  public void requireMember(Long orgId, Long userId) {
    requireMemberEntity(orgId, userId);
  }

  public boolean isMember(Long orgId, Long userId) {
    if (userId == null) {
      return false;
    }
    return memberRepository.findByOrgIdAndUserId(orgId, userId).isPresent();
  }

  public boolean isAdmin(Long orgId, Long userId) {
    if (userId == null) {
      return false;
    }
    OrganizationEntity org = organizationRepository.findById(orgId).orElse(null);
    if (org != null && org.getOwnerId().equals(userId)) {
      return true;
    }
    return memberRepository
        .findByOrgIdAndUserId(orgId, userId)
        .map(m -> m.getRole() != OrgRole.MEMBER)
        .orElse(false);
  }

  /** Org member, admin, or owner — used for draft tournament/match preview. */
  public boolean canAccessOrg(Long orgId, Long userId) {
    return isMember(orgId, userId) || isAdmin(orgId, userId);
  }

  private OrganizationMemberEntity requireMemberEntity(Long orgId, Long userId) {
    return memberRepository
        .findByOrgIdAndUserId(orgId, userId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a member"));
  }

  public OrganizationEntity getOrg(Long orgId) {
    return organizationRepository
        .findById(orgId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Org not found"));
  }

  public List<OrgMemberSearchResult> searchMembers(Long orgId, Long userId, String query) {
    requireAdmin(orgId, userId);
    String q = query == null ? "" : query.trim();
    if (q.length() < 2) {
      return List.of();
    }
    String needle = q.toLowerCase();
    OrganizationEntity org = getOrg(orgId);
    List<OrgMemberSearchResult> results = new ArrayList<>();
    Set<Long> seen = new HashSet<>();

    userRepository
        .findById(org.getOwnerId())
        .filter(u -> matchesMemberSearch(u, needle))
        .ifPresent(
            u -> {
              results.add(toMemberSearch(u, OrgRole.OWNER.name()));
              seen.add(u.getId());
            });

    for (OrganizationMemberEntity member : memberRepository.findByOrgId(orgId)) {
      if (seen.contains(member.getUserId())) {
        continue;
      }
      userRepository
          .findById(member.getUserId())
          .filter(u -> matchesMemberSearch(u, needle))
          .ifPresent(
              u -> {
                results.add(toMemberSearch(u, member.getRole().name()));
                seen.add(u.getId());
              });
    }

    return results.stream().limit(8).toList();
  }

  private static boolean matchesMemberSearch(UserEntity user, String needle) {
    return user.getEmail().toLowerCase().contains(needle)
        || (user.getDisplayName() != null
            && user.getDisplayName().toLowerCase().contains(needle));
  }

  private static OrgMemberSearchResult toMemberSearch(UserEntity user, String role) {
    return new OrgMemberSearchResult(user.getId(), user.getEmail(), user.getDisplayName(), role);
  }

  private OrganizationResponse toResponse(OrganizationEntity org, String myRole) {
    return new OrganizationResponse(
        org.getId(), org.getName(), org.getSlug(), org.getDescription(), org.getOwnerId(), myRole);
  }
}
