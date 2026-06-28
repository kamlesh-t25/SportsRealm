package com.sportrealm.repository;

import com.sportrealm.domain.PlayerEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerRepository extends JpaRepository<PlayerEntity, Long> {
  List<PlayerEntity> findByOrgIdOrderByNameAsc(Long orgId);

  List<PlayerEntity> findByOrgIdOrderByPrimaryRoleAscNameAsc(Long orgId);

  List<PlayerEntity> findByOrgIdAndPrimaryRoleOrderByNameAsc(Long orgId, String primaryRole);

  Optional<PlayerEntity> findByUserId(Long userId);

  Optional<PlayerEntity> findByUserIdAndOrgIdIsNull(Long userId);

  List<PlayerEntity> findAllByUserId(Long userId);

  Optional<PlayerEntity> findByOrgIdAndUserId(Long orgId, Long userId);
}
