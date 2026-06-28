package com.sportrealm.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;

import com.sportrealm.domain.TeamEntity;
import com.sportrealm.domain.TeamJoinPolicy;
import com.sportrealm.domain.TeamMemberEntity;
import com.sportrealm.domain.TeamMemberRole;
import com.sportrealm.domain.TeamMemberStatus;
import com.sportrealm.domain.UserEntity;
import com.sportrealm.dto.TeamMemberResponse;
import com.sportrealm.repository.MatchRepository;
import com.sportrealm.repository.PlayerRepository;
import com.sportrealm.repository.TeamMemberRepository;
import com.sportrealm.repository.TeamRepository;
import com.sportrealm.repository.TournamentRepository;
import com.sportrealm.repository.TournamentSquadRepository;
import com.sportrealm.repository.TournamentStandingRepository;
import com.sportrealm.repository.TournamentTeamRepository;
import com.sportrealm.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class TeamServiceTest {

  @Mock private TeamRepository teamRepository;
  @Mock private TeamMemberRepository teamMemberRepository;
  @Mock private TournamentTeamRepository tournamentTeamRepository;
  @Mock private TournamentRepository tournamentRepository;
  @Mock private TournamentSquadRepository tournamentSquadRepository;
  @Mock private MatchRepository matchRepository;
  @Mock private TournamentStandingRepository standingRepository;
  @Mock private UserRepository userRepository;
  @Mock private PlayerRepository playerRepository;
  @Mock private PlayerRoleService playerRoleService;
  @Mock private StandingsService standingsService;

  @InjectMocks private TeamService teamService;

  private TeamEntity team;
  private TeamMemberEntity activeMember;
  private TeamMemberEntity pendingMember;

  @BeforeEach
  void setUp() {
    team = new TeamEntity();
    team.setId(1L);
    team.setName("Demo XI");
    team.setCreatedByUserId(10L);

    activeMember = new TeamMemberEntity();
    activeMember.setTeamId(1L);
    activeMember.setUserId(20L);
    activeMember.setStatus(TeamMemberStatus.ACTIVE);
    activeMember.setRole(TeamMemberRole.MEMBER);

    pendingMember = new TeamMemberEntity();
    pendingMember.setTeamId(1L);
    pendingMember.setUserId(30L);
    pendingMember.setStatus(TeamMemberStatus.PENDING);
    pendingMember.setRole(TeamMemberRole.MEMBER);
  }

  @Test
  void listMembers_allowsActiveMemberAndHidesPending() {
    when(teamRepository.findById(1L)).thenReturn(Optional.of(team));
    when(teamMemberRepository.findByTeamIdAndUserId(1L, 20L)).thenReturn(Optional.of(activeMember));
    when(teamMemberRepository.findByTeamIdOrderByCreatedAtAsc(1L))
        .thenReturn(List.of(activeMember, pendingMember));
    when(userRepository.findById(20L)).thenReturn(Optional.of(user(20L, "Alex")));

    List<TeamMemberResponse> members = teamService.listMembers(1L, 20L);

    assertEquals(1, members.size());
    assertEquals(20L, members.get(0).userId());
  }

  @Test
  void listMembers_captainSeesPendingRequests() {
    when(teamRepository.findById(1L)).thenReturn(Optional.of(team));
    when(teamMemberRepository.findByTeamIdOrderByCreatedAtAsc(1L))
        .thenReturn(List.of(activeMember, pendingMember));
    when(userRepository.findById(20L)).thenReturn(Optional.of(user(20L, "Alex")));
    when(userRepository.findById(30L)).thenReturn(Optional.of(user(30L, "Sam")));

    List<TeamMemberResponse> members = teamService.listMembers(1L, 10L);

    assertEquals(2, members.size());
  }

  @Test
  void listMembers_rejectsNonMember() {
    when(teamRepository.findById(1L)).thenReturn(Optional.of(team));
    when(teamMemberRepository.findByTeamIdAndUserId(1L, 99L)).thenReturn(Optional.empty());

    assertThrows(ResponseStatusException.class, () -> teamService.listMembers(1L, 99L));
  }

  @Test
  void join_alwaysCreatesPendingRequest() {
    TeamEntity team = new TeamEntity();
    team.setId(1L);
    team.setCreatedByUserId(10L);
    team.setJoinPolicy(TeamJoinPolicy.OPEN);
    when(teamRepository.findById(1L)).thenReturn(Optional.of(team));
    when(teamMemberRepository.findByTeamIdAndUserId(1L, 20L)).thenReturn(Optional.empty());

    teamService.join(1L, 20L);

    org.mockito.ArgumentCaptor<TeamMemberEntity> captor =
        org.mockito.ArgumentCaptor.forClass(TeamMemberEntity.class);
    org.mockito.Mockito.verify(teamMemberRepository).save(captor.capture());
    assertEquals(TeamMemberStatus.PENDING, captor.getValue().getStatus());
  }

  @Test
  void deleteTeam_softDeletesAndKeepsHistoricalRow() {
    when(teamRepository.findById(1L)).thenReturn(Optional.of(team));
    when(tournamentTeamRepository.findByTeamId(1L)).thenReturn(List.of());

    teamService.deleteTeam(1L, 10L);

    org.junit.jupiter.api.Assertions.assertNotNull(team.getDeletedAt());
    verify(teamRepository).save(team);
    verify(teamRepository, never()).delete(team);
    verify(teamMemberRepository, never()).deleteAll(org.mockito.ArgumentMatchers.anyList());
  }

  @Test
  void deleteTeam_rejectsNonCaptain() {
    when(teamRepository.findById(1L)).thenReturn(Optional.of(team));
    when(teamMemberRepository.findByTeamIdAndUserId(1L, 99L)).thenReturn(Optional.empty());

    assertThrows(ResponseStatusException.class, () -> teamService.deleteTeam(1L, 99L));
    verify(teamRepository, never()).delete(team);
  }

  private static UserEntity user(Long id, String name) {
    UserEntity user = new UserEntity();
    user.setId(id);
    user.setDisplayName(name);
    user.setEmail(name.toLowerCase() + "@demo.local");
    return user;
  }
}
