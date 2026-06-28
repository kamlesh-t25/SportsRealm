package com.sportrealm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(
    name = "match_playing_xi",
    uniqueConstraints =
        @UniqueConstraint(columnNames = {"match_id", "team_id", "player_id"}))
@Getter
@Setter
public class MatchPlayingXiEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "match_id", nullable = false)
  private Long matchId;

  @Column(name = "team_id", nullable = false)
  private Long teamId;

  @Column(name = "player_id", nullable = false)
  private Long playerId;

  @Column(nullable = false)
  private Instant confirmedAt = Instant.now();
}
