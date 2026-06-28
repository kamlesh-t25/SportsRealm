package com.sportrealm.service;

import com.sportrealm.domain.OrganizationEntity;
import com.sportrealm.domain.OrganizationMemberEntity;
import com.sportrealm.domain.OrganizationMemberEntity.OrgRole;
import com.sportrealm.domain.SportEntity;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.domain.TournamentKind;
import com.sportrealm.repository.OrganizationMemberRepository;
import com.sportrealm.repository.OrganizationRepository;
import com.sportrealm.repository.SportRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FriendlyPoolService {

  public static final String SYSTEM_ORG_SLUG = "sportrealm-pickup";
  public static final String FRIENDLY_TOURNAMENT_SLUG = "friendly-matches";

  private final OrganizationRepository organizationRepository;
  private final OrganizationMemberRepository memberRepository;
  private final TournamentRepository tournamentRepository;
  private final SportRepository sportRepository;
  private final UserRepository userRepository;

  public FriendlyPoolService(
      OrganizationRepository organizationRepository,
      OrganizationMemberRepository memberRepository,
      TournamentRepository tournamentRepository,
      SportRepository sportRepository,
      UserRepository userRepository) {
    this.organizationRepository = organizationRepository;
    this.memberRepository = memberRepository;
    this.tournamentRepository = tournamentRepository;
    this.sportRepository = sportRepository;
    this.userRepository = userRepository;
  }

  public TournamentEntity requireFriendlyPool() {
    return tournamentRepository
        .findFirstByKind(TournamentKind.FRIENDLY_POOL)
        .orElseThrow(
            () ->
                new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Friendly match pool is not configured"));
  }

  @Transactional
  public void ensureFriendlyPool() {
    if (tournamentRepository.findFirstByKind(TournamentKind.FRIENDLY_POOL).isPresent()) {
      return;
    }
    Long ownerId =
        userRepository.findAll().stream()
            .findFirst()
            .map(u -> u.getId())
            .orElseThrow(() -> new IllegalStateException("No users available for system org owner"));

    OrganizationEntity org =
        organizationRepository
            .findBySlug(SYSTEM_ORG_SLUG)
            .orElseGet(
                () -> {
                  OrganizationEntity created = new OrganizationEntity();
                  created.setName("SportRealm Pickup");
                  created.setSlug(SYSTEM_ORG_SLUG);
                  created.setDescription("System pool for friendly pickup matches");
                  created.setOwnerId(ownerId);
                  created.setSystemOrg(true);
                  return organizationRepository.save(created);
                });

    if (!memberRepository.findByOrgIdAndUserId(org.getId(), ownerId).isPresent()) {
      OrganizationMemberEntity member = new OrganizationMemberEntity();
      member.setOrgId(org.getId());
      member.setUserId(ownerId);
      member.setRole(OrgRole.OWNER);
      memberRepository.save(member);
    }

    SportEntity cricket =
        sportRepository
            .findByKeyName("cricket")
            .orElseThrow(() -> new IllegalStateException("Cricket sport missing"));

    TournamentEntity tournament = new TournamentEntity();
    tournament.setOrgId(org.getId());
    tournament.setSportId(cricket.getId());
    tournament.setName("Friendly matches");
    tournament.setSlug(FRIENDLY_TOURNAMENT_SLUG);
    tournament.setKind(TournamentKind.FRIENDLY_POOL);
    tournament.setStatus(TournamentStatus.LIVE);
    tournament.setOversPerInnings(20);
    tournament.setSuperOverOnTie(true);
    tournamentRepository.save(tournament);
  }
}
