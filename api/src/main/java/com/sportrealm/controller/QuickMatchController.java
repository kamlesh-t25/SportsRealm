package com.sportrealm.controller;

import com.sportrealm.dto.CreateQuickMatchRequest;
import com.sportrealm.dto.MatchResponse;
import com.sportrealm.dto.ScorerCandidateResponse;
import com.sportrealm.dto.UpdateMatchBallTypeRequest;
import com.sportrealm.service.AuthContext;
import com.sportrealm.service.QuickMatchService;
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
@RequestMapping("/api/quick-matches")
public class QuickMatchController {

  private final QuickMatchService quickMatchService;
  private final AuthContext authContext;

  public QuickMatchController(QuickMatchService quickMatchService, AuthContext authContext) {
    this.quickMatchService = quickMatchService;
    this.authContext = authContext;
  }

  @PostMapping
  public MatchResponse create(@Valid @RequestBody CreateQuickMatchRequest request) {
    return quickMatchService.create(authContext.requireUserId(), request);
  }

  @GetMapping("/scorer-candidates")
  public List<ScorerCandidateResponse> scorerCandidates(
      @RequestParam(defaultValue = "") String q) {
    authContext.requireUserId();
    return quickMatchService.searchScorerCandidates(q);
  }

  @PatchMapping("/{matchId}/ball-type")
  public MatchResponse updateBallType(
      @PathVariable Long matchId, @Valid @RequestBody UpdateMatchBallTypeRequest request) {
    return quickMatchService.updateBallType(
        matchId, authContext.requireUserId(), request.ballType());
  }
}
