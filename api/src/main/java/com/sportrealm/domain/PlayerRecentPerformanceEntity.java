package com.sportrealm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "player_recent_performances")
@Getter
@Setter
public class PlayerRecentPerformanceEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long playerId;

  @Column(nullable = false)
  private Long matchId;

  private int runs;
  /** Balls faced when batting. */
  private int balls;
  private int ballsBowled;
  private int wickets;
  private int catches;
  private int stumpings;
  private int runOuts;

  @Column(length = 120)
  private String dismissal;

  @Column(nullable = false)
  private Instant playedAt = Instant.now();
}
