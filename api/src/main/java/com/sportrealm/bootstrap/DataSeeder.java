package com.sportrealm.bootstrap;

import com.sportrealm.domain.OrganizationEntity;
import com.sportrealm.domain.OrganizationMemberEntity;
import com.sportrealm.domain.OrganizationMemberEntity.OrgRole;
import com.sportrealm.domain.PlayerEntity;
import com.sportrealm.domain.SportEntity;
import com.sportrealm.domain.TeamEntity;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentEntity.TournamentStatus;
import com.sportrealm.domain.TournamentSquadEntity;
import com.sportrealm.domain.TournamentTeamEntity;
import com.sportrealm.domain.UserEntity;
import com.sportrealm.repository.OrganizationMemberRepository;
import com.sportrealm.repository.OrganizationRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.SportRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.TournamentSquadRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import com.sportrealm.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataSeeder implements CommandLineRunner {

  private final SportRepository sportRepository;
  private final UserRepository userRepository;
  private final OrganizationRepository organizationRepository;
  private final OrganizationMemberRepository memberRepository;
  private final TeamRepository teamRepository;
  private final PlayerRepository playerRepository;
  private final TournamentRepository tournamentRepository;
  private final TournamentTeamRepository tournamentTeamRepository;
  private final TournamentSquadRepository squadRepository;
  private final PasswordEncoder passwordEncoder;

  public DataSeeder(
      SportRepository sportRepository,
      UserRepository userRepository,
      OrganizationRepository organizationRepository,
      OrganizationMemberRepository memberRepository,
      TeamRepository teamRepository,
      PlayerRepository playerRepository,
      TournamentRepository tournamentRepository,
      TournamentTeamRepository tournamentTeamRepository,
      TournamentSquadRepository squadRepository,
      PasswordEncoder passwordEncoder) {
    this.sportRepository = sportRepository;
    this.userRepository = userRepository;
    this.organizationRepository = organizationRepository;
    this.memberRepository = memberRepository;
    this.teamRepository = teamRepository;
    this.playerRepository = playerRepository;
    this.tournamentRepository = tournamentRepository;
    this.tournamentTeamRepository = tournamentTeamRepository;
    this.squadRepository = squadRepository;
    this.passwordEncoder = passwordEncoder;
  }

  @Override
  public void run(String... args) {
    if (sportRepository.count() == 0) {
      SportEntity cricket = new SportEntity();
      cricket.setKeyName("cricket");
      cricket.setName("Cricket");
      sportRepository.save(cricket);
    }

    if (userRepository.findByEmailIgnoreCase("admin@demo.local").isEmpty()) {
      UserEntity admin = new UserEntity();
      admin.setEmail("admin@demo.local");
      admin.setDisplayName("Demo Admin");
      admin.setPasswordHash(passwordEncoder.encode("demo1234"));
      userRepository.save(admin);

      UserEntity scorer = new UserEntity();
      scorer.setEmail("scorer@demo.local");
      scorer.setDisplayName("Demo Scorer");
      scorer.setPasswordHash(passwordEncoder.encode("demo1234"));
      userRepository.save(scorer);

      OrganizationEntity org = new OrganizationEntity();
      org.setName("Demo Cricket League");
      org.setSlug("demo-cricket");
      org.setDescription("Sample organization for SportRealm demo");
      org.setOwnerId(admin.getId());
      organizationRepository.save(org);

      OrganizationMemberEntity adminMember = new OrganizationMemberEntity();
      adminMember.setOrgId(org.getId());
      adminMember.setUserId(admin.getId());
      adminMember.setRole(OrgRole.OWNER);
      memberRepository.save(adminMember);

      OrganizationMemberEntity scorerMember = new OrganizationMemberEntity();
      scorerMember.setOrgId(org.getId());
      scorerMember.setUserId(scorer.getId());
      scorerMember.setRole(OrgRole.MEMBER);
      memberRepository.save(scorerMember);

      TeamEntity mi = createTeam(org.getId(), admin.getId(), "Mumbai Strikers", "MI");
      TeamEntity csk = createTeam(org.getId(), admin.getId(), "Chennai Kings", "CSK");
      TeamEntity rcb = createTeam(org.getId(), admin.getId(), "Bangalore Royals", "RCB");
      TeamEntity dc = createTeam(org.getId(), admin.getId(), "Delhi Capitals XI", "DC");

      PlayerEntity[] miPlayers = seedPlayers(org.getId(), "MI", 11);
      PlayerEntity[] cskPlayers = seedPlayers(org.getId(), "CSK", 11);

      SportEntity cricket = sportRepository.findByKeyName("cricket").orElseThrow();
      TournamentEntity tournament = new TournamentEntity();
      tournament.setOrgId(org.getId());
      tournament.setSportId(cricket.getId());
      tournament.setName("Demo T20 Cup");
      tournament.setSlug("demo-t20");
      tournament.setStatus(TournamentStatus.UPCOMING);
      tournament.setOversPerInnings(2);
      tournament.setVenue("College Ground");
      tournamentRepository.save(tournament);

      registerTeam(tournament.getId(), mi.getId(), miPlayers);
      registerTeam(tournament.getId(), csk.getId(), cskPlayers);
      registerTeam(tournament.getId(), rcb.getId(), seedPlayers(org.getId(), "RCB", 5));
      registerTeam(tournament.getId(), dc.getId(), seedPlayers(org.getId(), "DC", 5));
    }
  }

  private TeamEntity createTeam(Long orgId, Long createdByUserId, String name, String shortName) {
    TeamEntity team = new TeamEntity();
    team.setOrgId(orgId);
    team.setName(name);
    team.setShortName(shortName);
    team.setCreatedByUserId(createdByUserId);
    team.setJoinPolicy(com.sportrealm.domain.TeamJoinPolicy.APPROVAL);
    return teamRepository.save(team);
  }

  private PlayerEntity[] seedPlayers(Long orgId, String prefix, int count) {
    PlayerEntity[] players = new PlayerEntity[count];
    for (int i = 1; i <= count; i++) {
      PlayerEntity p = new PlayerEntity();
      p.setOrgId(orgId);
      p.setName(prefix + " Player " + i);
      players[i - 1] = playerRepository.save(p);
    }
    return players;
  }

  private void registerTeam(Long tournamentId, Long teamId, PlayerEntity[] players) {
    TournamentTeamEntity tt = new TournamentTeamEntity();
    tt.setTournamentId(tournamentId);
    tt.setTeamId(teamId);
    tournamentTeamRepository.save(tt);
    for (PlayerEntity player : players) {
      TournamentSquadEntity sq = new TournamentSquadEntity();
      sq.setTournamentId(tournamentId);
      sq.setTeamId(teamId);
      sq.setPlayerId(player.getId());
      squadRepository.save(sq);
    }
  }
}
