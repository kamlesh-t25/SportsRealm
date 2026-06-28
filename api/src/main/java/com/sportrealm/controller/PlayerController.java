package com.sportrealm.controller;

import com.sportrealm.dto.PageResponse;
import com.sportrealm.dto.PlayerAwardRow;
import com.sportrealm.dto.PlayerProfileResponse;
import com.sportrealm.dto.PlayerRecentFormRow;
import com.sportrealm.dto.PlayerTournamentStatsRow;
import com.sportrealm.dto.UpdatePlayerProfileRequest;
import com.sportrealm.service.AuthContext;
import com.sportrealm.service.PlayerService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/players")
public class PlayerController {

  private final PlayerService playerService;
  private final AuthContext authContext;

  public PlayerController(PlayerService playerService, AuthContext authContext) {
    this.playerService = playerService;
    this.authContext = authContext;
  }

  @GetMapping("/me/recent-form")
  public List<PlayerRecentFormRow> recentForm() {
    return playerService.recentFormForUser(authContext.currentUserId());
  }

  @GetMapping("/me/tournament-stats")
  public PageResponse<PlayerTournamentStatsRow> tournamentStats(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "5") int size) {
    return playerService.tournamentStatsPageForUser(authContext.currentUserId(), page, size);
  }

  @GetMapping("/me/awards")
  public PageResponse<PlayerAwardRow> myAwards(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "5") int size) {
    return playerService.awardsForUser(authContext.currentUserId(), page, size);
  }

  @GetMapping("/me")
  public PlayerProfileResponse myProfile() {
    return playerService.getMyLinkedProfile(authContext.currentUserId());
  }

  @GetMapping("/{id}/profile")
  public PlayerProfileResponse profile(@PathVariable Long id) {
    return playerService.getProfile(id, authContext.currentUserId());
  }

  @GetMapping("/{id}/recent-form")
  public List<PlayerRecentFormRow> playerRecentForm(@PathVariable Long id) {
    return playerService.recentFormForPlayer(id);
  }

  @GetMapping("/{id}/tournament-stats")
  public PageResponse<PlayerTournamentStatsRow> playerTournamentStats(
      @PathVariable Long id,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "5") int size) {
    return playerService.tournamentStatsPageForPlayer(id, page, size);
  }

  @GetMapping("/{id}/awards")
  public PageResponse<PlayerAwardRow> playerAwards(
      @PathVariable Long id,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "5") int size) {
    return playerService.awardsForPlayer(id, page, size);
  }

  @PatchMapping("/{id}/profile")
  public PlayerProfileResponse updateProfile(
      @PathVariable Long id, @Valid @RequestBody UpdatePlayerProfileRequest request) {
    return playerService.updateProfile(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/claim")
  public PlayerProfileResponse claim(@PathVariable Long id) {
    return playerService.claimProfile(id, authContext.currentUserId());
  }
}
