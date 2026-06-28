package com.sportrealm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(
    name = "player_role_options",
    uniqueConstraints = @UniqueConstraint(columnNames = {"category", "code"}))
@Getter
@Setter
public class PlayerRoleOptionEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 30)
  private String category;

  @Column(nullable = false, length = 50)
  private String code;

  @Column(nullable = false, length = 120)
  private String label;

  @Column(nullable = false)
  private int sortOrder;
}
