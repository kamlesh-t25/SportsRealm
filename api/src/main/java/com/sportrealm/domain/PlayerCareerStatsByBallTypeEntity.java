package com.sportrealm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "player_career_stats_by_ball_type")
@Getter
@Setter
public class PlayerCareerStatsByBallTypeEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long playerId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private BallType ballType;

  private int matchesPlayed;
  private int matchesWon;
  private int matchesLost;
  private int matchesTied;

  private int runs;
  private int ballsFaced;
  private int fours;
  private int sixes;
  private int dismissals;
  private int highestScore;

  private int wickets;
  private int ballsBowled;
  private int runsConceded;
  private int bestBowlingWickets;
  private int bestBowlingRuns;

  private int catches;
  private int stumpings;
  private int runOuts;

  private int matchesAsCaptain;
  private int tossesWonAsCaptain;
  private int matchesWonAsCaptain;
}
