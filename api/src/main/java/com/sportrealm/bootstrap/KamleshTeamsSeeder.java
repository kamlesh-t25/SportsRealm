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

/**
 * Seeds 16 captain-owned teams with 12–16 active members for local tournament testing.
 * Runs only when {@code kamlesh.takhar@myntra.com} exists; idempotent on restart.
 */
@Component
@Order(56)
public class KamleshTeamsSeeder implements CommandLineRunner {

  private static final Logger log = LoggerFactory.getLogger(KamleshTeamsSeeder.class);

  private static final String CAPTAIN_EMAIL = "kamlesh.takhar@myntra.com";
  private static final String TEAM_PREFIX = "KT Demo Squad ";
  private static final int TEAM_COUNT = 16;
  private static final int MIN_MEMBERS = 12;
  private static final int MEMBER_SPREAD = 5;

  private static final String[] FIRST_NAMES = {
    "Aarav", "Vihaan", "Arjun", "Rohan", "Kabir", "Ishaan", "Advait", "Dhruv",
    "Karan", "Nikhil", "Rahul", "Siddharth", "Varun", "Akash", "Manish", "Vivek",
    "Priya", "Ananya", "Neha", "Kavya", "Sneha", "Pooja", "Riya", "Meera"
  };

  private static final String[] LAST_NAMES = {
    "Sharma", "Patel", "Singh", "Kumar", "Gupta", "Reddy", "Iyer", "Mehta",
    "Joshi", "Desai", "Nair", "Kapoor", "Malhotra", "Chopra", "Verma", "Rao"
  };

  private static final String[] PRIMARY_ROLES = {
    "BATSMAN", "BOWLER", "ALL_ROUNDER", "WICKET_KEEPER"
  };

  private final UserRepository userRepository;
  private final TeamRepository teamRepository;
  private final TeamMemberRepository teamMemberRepository;
  private final PlayerRepository playerRepository;
  private final PasswordEncoder passwordEncoder;

  public KamleshTeamsSeeder(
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
    UserEntity captain = userRepository.findByEmailIgnoreCase(CAPTAIN_EMAIL).orElse(null);
    if (captain == null) {
      log.debug("Skipping Kamlesh teams seed — {} not registered yet", CAPTAIN_EMAIL);
      return;
    }

    long owned =
        teamRepository.findByCreatedByUserIdOrderByNameAsc(captain.getId()).stream()
            .filter(t -> t.getName().startsWith(TEAM_PREFIX))
            .count();
    boolean squadsReady = owned >= TEAM_COUNT && allSquadsReady(captain.getId());

    if (!squadsReady) {
      for (int i = 1; i <= TEAM_COUNT; i++) {
        ensureDemoSquad(captain, i);
      }
      log.info(
          "Ensured {} teams ({}–{} members each) for {} → My teams",
          TEAM_COUNT,
          MIN_MEMBERS,
          MIN_MEMBERS + MEMBER_SPREAD - 1,
          CAPTAIN_EMAIL);
    } else {
      log.debug(
          "Kamlesh teams seed already applied ({} teams for {})", owned, CAPTAIN_EMAIL);
    }

    backfillDemoPlayerProfiles(captain);
  }

  private boolean allSquadsReady(Long captainId) {
    for (int i = 1; i <= TEAM_COUNT; i++) {
      String teamName = TEAM_PREFIX + String.format("%02d", i);
      TeamEntity team = teamRepository.findByNameIgnoreCase(teamName).orElse(null);
      if (team == null || !captainId.equals(team.getCreatedByUserId())) {
        return false;
      }
      int expected = MIN_MEMBERS + ((i - 1) % MEMBER_SPREAD);
      long active =
          teamMemberRepository.countByTeamIdAndStatus(team.getId(), TeamMemberStatus.ACTIVE);
      if (active != expected) {
        return false;
      }
    }
    return true;
  }

  private void ensureDemoSquad(UserEntity captain, int squadIndex) {
    String teamName = TEAM_PREFIX + String.format("%02d", squadIndex);
    int targetMembers = MIN_MEMBERS + ((squadIndex - 1) % MEMBER_SPREAD);
    String shortName = "KTS" + String.format("%02d", squadIndex);

    TeamEntity team =
        teamRepository
            .findByNameIgnoreCase(teamName)
            .map(
                existing -> {
                  existing.setCreatedByUserId(captain.getId());
                  existing.setShortName(shortName);
                  existing.setJoinPolicy(TeamJoinPolicy.APPROVAL);
                  return teamRepository.save(existing);
                })
            .orElseGet(
                () -> {
                  TeamEntity created = new TeamEntity();
                  created.setName(teamName);
                  created.setShortName(shortName);
                  created.setCreatedByUserId(captain.getId());
                  created.setJoinPolicy(TeamJoinPolicy.APPROVAL);
                  return teamRepository.save(created);
                });

    reassignCaptain(team.getId(), captain.getId());
    purgeNonCaptainMembers(team.getId(), captain.getId());
    for (int p = 1; p < targetMembers; p++) {
      UserEntity player = ensurePlayer(squadIndex, p);
      ensurePlayerProfile(player, squadIndex, p);
      ensureActiveMember(team.getId(), player.getId(), TeamMemberRole.MEMBER);
    }
  }

  private void backfillDemoPlayerProfiles(UserEntity captain) {
    ensurePlayerProfile(captain, 0, 0);
    for (int squadIndex = 1; squadIndex <= TEAM_COUNT; squadIndex++) {
      int targetMembers = MIN_MEMBERS + ((squadIndex - 1) % MEMBER_SPREAD);
      for (int playerIndex = 1; playerIndex < targetMembers; playerIndex++) {
        String email = String.format("kt-s%02d-p%02d@myntra.demo", squadIndex, playerIndex);
        final int squad = squadIndex;
        final int player = playerIndex;
        userRepository
            .findByEmailIgnoreCase(email)
            .ifPresent(user -> ensurePlayerProfile(user, squad, player));
      }
    }
  }

  private void ensurePlayerProfile(UserEntity user, int squadIndex, int playerIndex) {
    String primaryRole = primaryRoleFor(squadIndex, playerIndex);
    String battingHand = playerIndex % 2 == 0 ? "RIGHT_HAND_BAT" : "LEFT_HAND_BAT";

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
      profile.setBattingHand(battingHand);
    }
    if (profile.getBowlingStyle() == null || profile.getBowlingStyle().isBlank()) {
      String bowlingStyle = bowlingStyleFor(primaryRole, playerIndex);
      if (bowlingStyle != null) {
        profile.setBowlingStyle(bowlingStyle);
      }
    }
    playerRepository.save(profile);
  }

  private static String primaryRoleFor(int squadIndex, int playerIndex) {
    if (squadIndex == 0) {
      return "ALL_ROUNDER";
    }
    return PRIMARY_ROLES[(squadIndex + playerIndex) % PRIMARY_ROLES.length];
  }

  private static String bowlingStyleFor(String primaryRole, int playerIndex) {
    return switch (primaryRole) {
      case "BOWLER" -> playerIndex % 2 == 0 ? "MEDIUM_FAST" : "FAST";
      case "ALL_ROUNDER" -> "OFF_SPIN";
      default -> null;
    };
  }

  private void purgeNonCaptainMembers(Long teamId, Long captainId) {
    for (TeamMemberEntity member :
        teamMemberRepository.findByTeamIdAndStatusOrderByCreatedAtAsc(teamId, TeamMemberStatus.ACTIVE)) {
      if (!captainId.equals(member.getUserId())) {
        teamMemberRepository.delete(member);
      }
    }
  }

  private void reassignCaptain(Long teamId, Long captainId) {
    for (TeamMemberEntity member : teamMemberRepository.findByTeamIdOrderByCreatedAtAsc(teamId)) {
      if (member.getRole() == TeamMemberRole.CAPTAIN
          && !captainId.equals(member.getUserId())
          && member.getStatus() == TeamMemberStatus.ACTIVE) {
        member.setRole(TeamMemberRole.MEMBER);
        teamMemberRepository.save(member);
      }
    }
    ensureActiveMember(teamId, captainId, TeamMemberRole.CAPTAIN);
  }

  private UserEntity ensurePlayer(int squadIndex, int playerIndex) {
    String email = String.format("kt-s%02d-p%02d@myntra.demo", squadIndex, playerIndex);
    return userRepository
        .findByEmailIgnoreCase(email)
        .orElseGet(
            () -> {
              UserEntity user = new UserEntity();
              user.setEmail(email);
              user.setDisplayName(buildDisplayName(squadIndex, playerIndex));
              user.setPasswordHash(passwordEncoder.encode("demo1234"));
              return userRepository.save(user);
            });
  }

  private String buildDisplayName(int squadIndex, int playerIndex) {
    int firstIdx = (squadIndex * 3 + playerIndex) % FIRST_NAMES.length;
    int lastIdx = (squadIndex + playerIndex * 2) % LAST_NAMES.length;
    return FIRST_NAMES[firstIdx] + " " + LAST_NAMES[lastIdx];
  }

  private void ensureActiveMember(Long teamId, Long userId, TeamMemberRole role) {
    var existing = teamMemberRepository.findByTeamIdAndUserId(teamId, userId);
    if (existing.isPresent()) {
      TeamMemberEntity member = existing.get();
      member.setStatus(TeamMemberStatus.ACTIVE);
      member.setRole(role);
      teamMemberRepository.save(member);
      return;
    }
    TeamMemberEntity member = new TeamMemberEntity();
    member.setTeamId(teamId);
    member.setUserId(userId);
    member.setRole(role);
    member.setStatus(TeamMemberStatus.ACTIVE);
    teamMemberRepository.save(member);
  }
}
