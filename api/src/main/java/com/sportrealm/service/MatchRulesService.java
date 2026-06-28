package com.sportrealm.service;

import com.sportrealm.domain.BallType;
import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchKind;
import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentKind;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MatchRulesService {

  public boolean isFriendly(MatchEntity match) {
    return match.getMatchKind() == MatchKind.FRIENDLY;
  }

  public boolean isFriendlyPool(TournamentEntity tournament) {
    return tournament.getKind() == TournamentKind.FRIENDLY_POOL;
  }

  public boolean countsForStandings(MatchEntity match, TournamentEntity tournament) {
    return !isFriendly(match) && !isFriendlyPool(tournament);
  }

  public boolean countsForBracket(MatchEntity match, TournamentEntity tournament) {
    return countsForStandings(match, tournament);
  }

  public BallType effectiveBallType(MatchEntity match, TournamentEntity tournament) {
    if (isFriendly(match)) {
      if (match.getBallType() == null) {
        throw new ResponseStatusException(
            HttpStatus.INTERNAL_SERVER_ERROR, "Friendly match is missing ball type");
      }
      return match.getBallType();
    }
    return tournament.getBallType() != null ? tournament.getBallType() : BallType.LEATHER;
  }
}
