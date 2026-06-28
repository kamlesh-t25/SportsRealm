package com.sportrealm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "tournaments")
@Getter
@Setter
public class TournamentEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long orgId;

  @Column(nullable = false)
  private Long sportId;

  @Column(nullable = false)
  private String name;

  @Column(nullable = false, length = 100)
  private String slug;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private TournamentStatus status = TournamentStatus.DRAFT;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private TournamentKind kind = TournamentKind.STANDARD;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private BallType ballType = BallType.LEATHER;

  @Column(nullable = false)
  private int oversPerInnings = 20;

  @Column(nullable = false)
  private int winPoints = 2;

  @Column(nullable = false)
  private int tiePoints = 1;

  /** When false, league/group ties end as shared points (tiePoints each) instead of a super over. */
  @Column(nullable = false)
  private boolean superOverOnTie = true;

  @Column(nullable = false)
  private int lossPoints = 0;

  private LocalDate startDate;
  private LocalDate endDate;

  @Column(length = 255)
  private String venue;

  /** JSON-serialized {@link com.sportrealm.dto.FixturePlanDto}. */
  @Column(columnDefinition = "TEXT")
  private String fixturePlanJson;

  @Column(nullable = false)
  private Instant createdAt = Instant.now();

  public enum TournamentStatus {
    DRAFT,
    UPCOMING,
    LIVE,
    COMPLETED,
    CANCELLED
  }
}
