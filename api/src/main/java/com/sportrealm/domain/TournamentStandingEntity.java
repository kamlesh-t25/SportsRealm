package com.sportrealm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "tournament_standings")
@Getter
@Setter
public class TournamentStandingEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long tournamentId;

  @Column(nullable = false)
  private Long teamId;

  private int played;
  private int won;
  private int lost;
  private int tied;
  private int noResult;
  private int points;

  @Column(precision = 8, scale = 3)
  private BigDecimal nrr = BigDecimal.ZERO;

  private int runsScored;
  private int runsConceded;
  private int ballsFaced;
  private int ballsBowled;
}
