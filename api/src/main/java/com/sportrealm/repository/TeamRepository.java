package com.sportrealm.repository;

import com.sportrealm.domain.TeamEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamRepository extends JpaRepository<TeamEntity, Long> {
  List<TeamEntity> findByOrgIdAndDeletedAtIsNullOrderByNameAsc(Long orgId);

  List<TeamEntity> findByCreatedByUserIdAndDeletedAtIsNullOrderByNameAsc(Long userId);

  boolean existsByNameIgnoreCaseAndDeletedAtIsNull(String name);

  Optional<TeamEntity> findByNameIgnoreCaseAndDeletedAtIsNull(String name);

  List<TeamEntity> findByNameContainingIgnoreCaseAndDeletedAtIsNullOrderByNameAsc(String name);

  List<TeamEntity> findByIdInAndDeletedAtIsNullOrderByNameAsc(Collection<Long> ids);

  Optional<TeamEntity> findByNameIgnoreCase(String name);

  List<TeamEntity> findByCreatedByUserIdOrderByNameAsc(Long userId);

  List<TeamEntity> findByOrgIdOrderByNameAsc(Long orgId);

  boolean existsByNameIgnoreCase(String name);

  List<TeamEntity> findByNameContainingIgnoreCaseOrderByNameAsc(String name);

  List<TeamEntity> findByIdInOrderByNameAsc(Collection<Long> ids);
}
