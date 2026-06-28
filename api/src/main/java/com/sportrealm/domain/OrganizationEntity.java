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
@Table(name = "organizations")
@Getter
@Setter
public class OrganizationEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false)
  private String name;

  @Column(nullable = false, unique = true, length = 100)
  private String slug;

  @Column(length = 500)
  private String description;

  @Column(nullable = false)
  private Long ownerId;

  @Column(nullable = false)
  private Instant createdAt = Instant.now();

  /** Hidden system org for pickup/friendly matches — excluded from admin hub. */
  @Column(nullable = false)
  private boolean systemOrg = false;
}
