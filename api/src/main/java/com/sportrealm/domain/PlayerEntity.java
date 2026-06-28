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
@Table(name = "players")
@Getter
@Setter
public class PlayerEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** Null for the account's personal cricket profile; set for org tournament rosters. */
  private Long orgId;

  private Long userId;

  @Column(nullable = false)
  private String name;

  @Column(length = 50)
  private String primaryRole;

  @Column(length = 50)
  private String battingHand;

  @Column(length = 50)
  private String bowlingStyle;

  @Column(nullable = false)
  private Instant createdAt = Instant.now();
}
