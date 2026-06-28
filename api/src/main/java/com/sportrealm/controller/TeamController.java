package com.sportrealm.controller;

import com.sportrealm.dto.AddTeamMemberRequest;
import com.sportrealm.dto.CreateTeamRequest;
import com.sportrealm.dto.PageResponse;
import com.sportrealm.dto.TeamJoinRequestResponse;
import com.sportrealm.dto.TeamMemberResponse;
import com.sportrealm.dto.TeamResponse;
import com.sportrealm.dto.UpdateTeamRequest;
import com.sportrealm.dto.UserSearchResult;
import com.sportrealm.service.AuthContext;
import com.sportrealm.service.TeamService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/teams")
public class TeamController {

  private final TeamService teamService;
  private final AuthContext authContext;

  public TeamController(TeamService teamService, AuthContext authContext) {
    this.teamService = teamService;
    this.authContext = authContext;
  }

  @PostMapping
  public TeamResponse create(@Valid @RequestBody CreateTeamRequest request) {
    return teamService.create(authContext.currentUserId(), request);
  }

  @GetMapping("/mine/pending-requests")
  public List<TeamJoinRequestResponse> pendingJoinRequests() {
    return teamService.listPendingJoinRequests(authContext.currentUserId());
  }

  @GetMapping("/user-search")
  public Object searchUsers(
      @RequestParam String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "8") int size,
      @RequestParam(defaultValue = "false") boolean paged) {
    if (paged) {
      return teamService.searchUsersForInvitePaged(authContext.currentUserId(), q, page, size);
    }
    return teamService.searchUsersForInvite(authContext.currentUserId(), q);
  }

  @GetMapping("/mine")
  public Object mine(
      @RequestParam(required = false) String section,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "8") int size) {
    if (section != null && !section.isBlank()) {
      return teamService.listMineSection(authContext.currentUserId(), section, page, size);
    }
    return teamService.listMine(authContext.currentUserId());
  }

  @GetMapping("/search")
  public Object search(
      @RequestParam String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "8") int size,
      @RequestParam(defaultValue = "false") boolean paged,
      @RequestParam(required = false) Long excludeTournamentId) {
    if (paged) {
      return teamService.searchPaged(
          q, authContext.currentUserId(), page, size, excludeTournamentId);
    }
    return teamService.search(q, authContext.currentUserId());
  }

  @GetMapping("/{teamId}")
  public TeamResponse get(@PathVariable Long teamId) {
    return teamService.getPublicSummary(teamId, authContext.currentUserId());
  }

  @PostMapping("/{teamId}/join")
  public TeamResponse join(@PathVariable Long teamId) {
    return teamService.join(teamId, authContext.currentUserId());
  }

  @GetMapping("/{teamId}/members")
  public Object members(
      @PathVariable Long teamId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "8") int size,
      @RequestParam(defaultValue = "false") boolean paged) {
    if (paged) {
      return teamService.listMembersPaged(
          teamId, authContext.currentUserId(), status, q, page, size);
    }
    return teamService.listMembers(teamId, authContext.currentUserId());
  }

  @PostMapping("/{teamId}/members/{userId}/approve")
  public void approve(@PathVariable Long teamId, @PathVariable Long userId) {
    teamService.approveMember(teamId, authContext.currentUserId(), userId);
  }

  @PostMapping("/{teamId}/members")
  public TeamMemberResponse addMember(
      @PathVariable Long teamId, @Valid @RequestBody AddTeamMemberRequest request) {
    return teamService.addMemberByEmail(teamId, authContext.currentUserId(), request);
  }

  @DeleteMapping("/{teamId}/members/{userId}")
  public void rejectMember(@PathVariable Long teamId, @PathVariable Long userId) {
    teamService.rejectMember(teamId, authContext.currentUserId(), userId);
  }

  @PatchMapping("/{teamId}")
  public TeamResponse updateTeam(
      @PathVariable Long teamId, @Valid @RequestBody UpdateTeamRequest request) {
    return teamService.updateTeam(teamId, authContext.currentUserId(), request);
  }

  @DeleteMapping("/{teamId}")
  public void deleteTeam(@PathVariable Long teamId) {
    teamService.deleteTeam(teamId, authContext.currentUserId());
  }
}
