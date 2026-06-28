package com.sportrealm.repository;

import com.sportrealm.domain.TournamentEntity;
import com.sportrealm.domain.TournamentKind;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TournamentRepository extends JpaRepository<TournamentEntity, Long> {
  List<TournamentEntity> findByOrgIdOrderByCreatedAtDesc(Long orgId);

  Optional<TournamentEntity> findByOrgIdAndSlug(Long orgId, String slug);

  Optional<TournamentEntity> findBySlug(String slug);

  List<TournamentEntity> findByStatusNotOrderByCreatedAtDesc(TournamentEntity.TournamentStatus status);

  Optional<TournamentEntity> findFirstByKind(TournamentKind kind);
}
