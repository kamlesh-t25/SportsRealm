package com.sportrealm.controller;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.dto.AssignScorerByEmailRequest;
import com.sportrealm.dto.AssignScorerRequest;
import com.sportrealm.dto.BallRequest;
import com.sportrealm.dto.CelebrationPreviewRequest;
import com.sportrealm.dto.InningsStartRequest;
import com.sportrealm.dto.MatchResponse;
import com.sportrealm.dto.MatchPauseRequest;
import com.sportrealm.dto.RainInterruptionRequest;
import com.sportrealm.dto.RescheduleMatchRequest;
import com.sportrealm.dto.RetireBatsmanRequest;
import com.sportrealm.dto.BowlerSelectRequest;
import com.sportrealm.dto.MatchAbandonRequest;
import com.sportrealm.dto.ScorerCandidateResponse;
import com.sportrealm.dto.ScoreEditRequest;
import com.sportrealm.dto.ScoreboardResponse;
import com.sportrealm.dto.SuperOverStartRequest;
import com.sportrealm.dto.PlayingXiStatusResponse;
import com.sportrealm.dto.SetPlayingXiRequest;
import com.sportrealm.dto.TossRequest;
import com.sportrealm.service.AuthContext;
import com.sportrealm.service.MatchService;
import com.sportrealm.service.ScoringService;
import com.sportrealm.sport.cricket.CricketMatchState;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

  private final MatchService matchService;
  private final ScoringService scoringService;
  private final AuthContext authContext;

  public MatchController(
      MatchService matchService, ScoringService scoringService, AuthContext authContext) {
    this.matchService = matchService;
    this.scoringService = scoringService;
    this.authContext = authContext;
  }

  @GetMapping("/mine")
  public List<MatchResponse> mine() {
    return matchService.listMine(authContext.currentUserId());
  }

  @GetMapping("/{id}")
  public MatchResponse get(@PathVariable Long id) {
    return matchService.getResponse(id, authContext.currentUserId());
  }

  @GetMapping("/{id}/scoreboard")
  public ScoreboardResponse scoreboard(@PathVariable Long id) {
    MatchEntity match = matchService.get(id);
    matchService.requireMatchReadAccess(match, authContext.currentUserId());
    return new ScoreboardResponse(scoringService.getScoreboard(id));
  }

  @PostMapping("/{id}/officials")
  public void assignScorer(@PathVariable Long id, @Valid @RequestBody AssignScorerRequest request) {
    matchService.assignScorer(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/officials/by-email")
  public void assignScorerByEmail(
      @PathVariable Long id, @Valid @RequestBody AssignScorerByEmailRequest request) {
    matchService.assignScorerByEmail(id, authContext.currentUserId(), request);
  }

  @GetMapping("/{id}/scorer-candidates")
  public List<ScorerCandidateResponse> scorerCandidates(
      @PathVariable Long id, @RequestParam(defaultValue = "") String q) {
    return matchService.searchScorerCandidatesForMatch(
        id, authContext.requireUserId(), q);
  }

  @GetMapping("/{id}/playing-xi")
  public PlayingXiStatusResponse playingXi(@PathVariable Long id) {
    MatchEntity match = matchService.get(id);
    matchService.requireMatchReadAccess(match, authContext.currentUserId());
    return matchService.getPlayingXiStatus(id);
  }

  @PutMapping("/{id}/playing-xi")
  public PlayingXiStatusResponse savePlayingXi(
      @PathVariable Long id, @Valid @RequestBody SetPlayingXiRequest request) {
    return matchService.savePlayingXi(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/toss")
  public CricketMatchState toss(@PathVariable Long id, @Valid @RequestBody TossRequest request) {
    matchService.requireScorer(id, authContext.currentUserId());
    return matchService.recordToss(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/innings/start")
  public CricketMatchState startInnings(
      @PathVariable Long id, @Valid @RequestBody InningsStartRequest request) {
    matchService.requireScorer(id, authContext.currentUserId());
    return scoringService.startInnings(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/super-over/start")
  public CricketMatchState startSuperOver(
      @PathVariable Long id, @Valid @RequestBody SuperOverStartRequest request) {
    matchService.requireScorer(id, authContext.currentUserId());
    return scoringService.startSuperOver(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/finalize")
  public CricketMatchState finalizeMatch(@PathVariable Long id) {
    matchService.requireScorer(id, authContext.currentUserId());
    return scoringService.finalizeMatch(id, authContext.currentUserId());
  }

  @PostMapping("/{id}/void-result")
  public CricketMatchState voidResult(
      @PathVariable Long id, @RequestParam(defaultValue = "false") boolean force) {
    return scoringService.voidMatchResult(id, authContext.currentUserId(), force);
  }

  @PostMapping("/{id}/balls")
  public CricketMatchState ball(@PathVariable Long id, @Valid @RequestBody BallRequest request) {
    matchService.requireScorer(id, authContext.currentUserId());
    return scoringService.submitBall(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/retire")
  public CricketMatchState retire(
      @PathVariable Long id, @Valid @RequestBody RetireBatsmanRequest request) {
    matchService.requireScorer(id, authContext.currentUserId());
    return scoringService.retireBatsman(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/celebration-preview")
  public void celebrationPreview(
      @PathVariable Long id, @Valid @RequestBody CelebrationPreviewRequest request) {
    matchService.requireScorer(id, authContext.currentUserId());
    scoringService.previewCelebration(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/bowler")
  public CricketMatchState selectBowler(
      @PathVariable Long id, @Valid @RequestBody BowlerSelectRequest request) {
    matchService.requireScorer(id, authContext.currentUserId());
    return scoringService.selectBowler(id, authContext.currentUserId(), request);
  }

  @DeleteMapping("/{id}/balls/last")
  public CricketMatchState undoLastBall(@PathVariable Long id) {
    matchService.requireScorer(id, authContext.currentUserId());
    return scoringService.undoLastEvent(id, authContext.currentUserId());
  }

  @PostMapping("/{id}/rain")
  public CricketMatchState rain(
      @PathVariable Long id, @Valid @RequestBody RainInterruptionRequest request) {
    matchService.requireScorer(id, authContext.currentUserId());
    return scoringService.applyRain(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/pause")
  public CricketMatchState pause(
      @PathVariable Long id, @Valid @RequestBody MatchPauseRequest request) {
    matchService.requireScorer(id, authContext.currentUserId());
    return scoringService.pauseMatch(id, authContext.currentUserId(), request);
  }

  @PostMapping("/{id}/resume")
  public CricketMatchState resume(@PathVariable Long id) {
    matchService.requireScorer(id, authContext.requireUserId());
    return scoringService.resumeMatch(id, authContext.requireUserId());
  }

  @PostMapping("/{id}/abandon")
  public CricketMatchState abandon(
      @PathVariable Long id, @Valid @RequestBody MatchAbandonRequest request) {
    matchService.requireScorer(id, authContext.requireUserId());
    return scoringService.abandonMatch(id, authContext.requireUserId(), request);
  }

  @PostMapping("/{id}/score-edit")
  public CricketMatchState editScorecard(
      @PathVariable Long id, @Valid @RequestBody ScoreEditRequest request) {
    matchService.requireScorer(id, authContext.requireUserId());
    return scoringService.editScorecard(id, authContext.requireUserId(), request);
  }

  @PatchMapping("/{id}/schedule")
  public MatchResponse reschedule(
      @PathVariable Long id, @Valid @RequestBody RescheduleMatchRequest request) {
    return matchService.reschedule(id, authContext.currentUserId(), request);
  }

}
