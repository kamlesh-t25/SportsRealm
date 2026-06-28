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
@Table(name = "teams")
@Getter
@Setter
public class TeamEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private Long orgId;

  @Column(nullable = false)
  private String name;

  @Column(nullable = false, length = 10)
  private String shortName;

  @Column(nullable = false)
  private Long createdByUserId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private TeamJoinPolicy joinPolicy = TeamJoinPolicy.APPROVAL;

  @Column(length = 2048)
  private String logoUrl;

  /** When set, team is hidden from My Teams and join search; match history is retained. */
  private Instant deletedAt;

  public boolean isDeleted() {
    return deletedAt != null;
  }
}
