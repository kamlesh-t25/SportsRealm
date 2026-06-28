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
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "matches")
@Getter
@Setter
public class MatchEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private Long tournamentId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private MatchKind matchKind = MatchKind.TOURNAMENT;

  /** Set only for {@link MatchKind#FRIENDLY}; tournament matches inherit tournament ball type. */
  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private BallType ballType;

  /** Null when knockout slot is TBD until a feeder match completes. */
  private Long homeTeamId;

  private Long awayTeamId;

  @Column(length = 50)
  private String round = "League";

  @Column(length = 50)
  private String groupName;

  private int matchNumber;

  private Instant scheduledAt;

  @Column(length = 255)
  private String venue;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private MatchStatus status = MatchStatus.SCHEDULED;

  private Long tossWinnerTeamId;

  @Enumerated(EnumType.STRING)
  @Column(length = 10)
  private TossChoice tossChoice;

  private Long winnerTeamId;

  @Column(length = 30)
  private String resultType;

  private Integer margin;

  @Column(length = 20)
  private String marginUnit;

  private Long motmPlayerId;

  /** Knockout bracket: winner advances into this match id. */
  private Long nextMatchId;

  /** HOME or AWAY slot in {@link #nextMatchId}. */
  @Column(length = 10)
  private String nextMatchSlot;

  @Column(nullable = false)
  private Instant createdAt = Instant.now();

  /** Set when scorer confirms result; side effects applied at this time. */
  private Instant finalizedAt;

  public enum MatchStatus {
    SCHEDULED,
    LIVE,
    /** Play halted mid-match (rain, bad light, etc.) — resume to continue. */
    STOPPED,
    INNINGS_BREAK,
    SUPER_OVER_BREAK,
    /** Scoring complete; awaiting scorer confirmation before standings/stats/bracket update. */
    RESULT_PENDING,
    COMPLETED,
    ABANDONED,
    NO_RESULT
  }

  public enum TossChoice {
    BAT,
    BOWL
  }
}
