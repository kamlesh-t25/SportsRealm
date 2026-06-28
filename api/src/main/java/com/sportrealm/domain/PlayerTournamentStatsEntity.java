package com.sportrealm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "player_tournament_stats")
@Getter
@Setter
public class PlayerTournamentStatsEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long tournamentId;

  @Column(nullable = false)
  private Long playerId;

  private int runs;
  private int ballsFaced;
  private int fours;
  private int sixes;
  private int wickets;
  private int ballsBowled;
  private int runsConceded;
  private int dismissals;
  private int highestScore;
  private int catches;
  private int stumpings;
  private int runOuts;
}
