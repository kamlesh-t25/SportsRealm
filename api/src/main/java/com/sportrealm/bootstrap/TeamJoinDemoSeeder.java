package com.sportrealm.bootstrap;

import com.sportrealm.domain.PlayerEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.domain.TeamJoinPolicy;
import com.sportrealm.domain.TeamMemberEntity;
import com.sportrealm.domain.TeamMemberRole;
import com.sportrealm.domain.TeamMemberStatus;
import com.sportrealm.domain.UserEntity;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.TeamMemberRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Demo teams with pending join requests for captain inbox testing. */
@Component
@Order(55)
public class TeamJoinDemoSeeder implements CommandLineRunner {

  private static final Logger log = LoggerFactory.getLogger(TeamJoinDemoSeeder.class);
  private static final String ABC_TEAM = "ABC XI";
  private static final String SYSTEMS_TEAM = "Systems X";

  private final UserRepository userRepository;
  private final TeamRepository teamRepository;
  private final TeamMemberRepository teamMemberRepository;
  private final PlayerRepository playerRepository;
  private final PasswordEncoder passwordEncoder;

  public TeamJoinDemoSeeder(
      UserRepository userRepository,
      TeamRepository teamRepository,
      TeamMemberRepository teamMemberRepository,
      PlayerRepository playerRepository,
      PasswordEncoder passwordEncoder) {
    this.userRepository = userRepository;
    this.teamRepository = teamRepository;
    this.teamMemberRepository = teamMemberRepository;
    this.playerRepository = playerRepository;
    this.passwordEncoder = passwordEncoder;
  }

  @Override
  @Transactional
  public void run(String... args) {
    UserEntity admin = userRepository.findByEmailIgnoreCase("admin@demo.local").orElse(null);
    if (admin == null) {
      return;
    }

    TeamEntity abc = ensureCaptainTeam(admin, ABC_TEAM, "ABC");
    TeamEntity systems = ensureCaptainTeam(admin, SYSTEMS_TEAM, "SYSX");

    UserEntity priya = ensureDemoUser("priya@demo.local", "Priya Sharma", "BATSMAN");
    UserEntity arjun = ensureDemoUser("arjun@demo.local", "Arjun Mehta", "BOWLER");
    UserEntity neha = ensureDemoUser("neha@demo.local", "Neha Patel", "ALL_ROUNDER");
    UserEntity rohan = ensureDemoUser("rohan@demo.local", "Rohan Singh", "WICKET_KEEPER");
    UserEntity kavya = ensureDemoUser("kavya@demo.local", "Kavya Iyer", "BATSMAN");

    ensurePendingJoin(abc.getId(), priya.getId());
    ensurePendingJoin(abc.getId(), arjun.getId());
    ensurePendingJoin(abc.getId(), neha.getId());
    ensurePendingJoin(systems.getId(), rohan.getId());
    ensurePendingJoin(systems.getId(), kavya.getId());

    log.info(
        "Demo join requests ready for {} and {} (login as admin@demo.local → My teams)",
        ABC_TEAM,
        SYSTEMS_TEAM);
  }

  private TeamEntity ensureCaptainTeam(UserEntity captain, String name, String shortName) {
    return teamRepository
        .findByNameIgnoreCase(name)
        .map(
            existing -> {
              ensureCaptainMembership(existing.getId(), captain.getId());
              existing.setJoinPolicy(TeamJoinPolicy.APPROVAL);
              return teamRepository.save(existing);
            })
        .orElseGet(
            () -> {
              TeamEntity team = new TeamEntity();
              team.setName(name);
              team.setShortName(shortName);
              team.setCreatedByUserId(captain.getId());
              team.setJoinPolicy(TeamJoinPolicy.APPROVAL);
              teamRepository.save(team);
              ensureCaptainMembership(team.getId(), captain.getId());
              return team;
            });
  }

  private void ensureCaptainMembership(Long teamId, Long userId) {
    if (teamMemberRepository.findByTeamIdAndUserId(teamId, userId).isPresent()) {
      return;
    }
    TeamMemberEntity captain = new TeamMemberEntity();
    captain.setTeamId(teamId);
    captain.setUserId(userId);
    captain.setRole(TeamMemberRole.CAPTAIN);
    captain.setStatus(TeamMemberStatus.ACTIVE);
    teamMemberRepository.save(captain);
  }

  private UserEntity ensureDemoUser(String email, String displayName, String primaryRole) {
    UserEntity user =
        userRepository
            .findByEmailIgnoreCase(email)
            .orElseGet(
                () -> {
                  UserEntity created = new UserEntity();
                  created.setEmail(email);
                  created.setDisplayName(displayName);
                  created.setPasswordHash(passwordEncoder.encode("demo1234"));
                  return userRepository.save(created);
                });
    ensurePlayerProfile(user, primaryRole);
    return user;
  }

  private void ensurePlayerProfile(UserEntity user, String primaryRole) {
    PlayerEntity profile =
        playerRepository
            .findByUserIdAndOrgIdIsNull(user.getId())
            .orElseGet(
                () -> {
                  PlayerEntity created = new PlayerEntity();
                  created.setUserId(user.getId());
                  created.setOrgId(null);
                  created.setName(user.getDisplayName());
                  return created;
                });
    profile.setName(user.getDisplayName());
    if (profile.getPrimaryRole() == null || profile.getPrimaryRole().isBlank()) {
      profile.setPrimaryRole(primaryRole);
    }
    if (profile.getBattingHand() == null || profile.getBattingHand().isBlank()) {
      profile.setBattingHand("RIGHT_HAND_BAT");
    }
    if (profile.getBowlingStyle() == null || profile.getBowlingStyle().isBlank()) {
      if ("BOWLER".equals(primaryRole)) {
        profile.setBowlingStyle("MEDIUM_FAST");
      } else if ("ALL_ROUNDER".equals(primaryRole)) {
        profile.setBowlingStyle("OFF_SPIN");
      }
    }
    playerRepository.save(profile);
  }

  private void ensurePendingJoin(Long teamId, Long userId) {
    var existing = teamMemberRepository.findByTeamIdAndUserId(teamId, userId);
    if (existing.isPresent()) {
      TeamMemberEntity member = existing.get();
      if (member.getStatus() == TeamMemberStatus.ACTIVE) {
        return;
      }
      if (member.getStatus() == TeamMemberStatus.PENDING) {
        return;
      }
    }
    TeamMemberEntity member = new TeamMemberEntity();
    member.setTeamId(teamId);
    member.setUserId(userId);
    member.setRole(TeamMemberRole.MEMBER);
    member.setStatus(TeamMemberStatus.PENDING);
    teamMemberRepository.save(member);
  }
}
