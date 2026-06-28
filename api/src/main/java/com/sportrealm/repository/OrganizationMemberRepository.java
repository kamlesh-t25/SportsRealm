package com.sportrealm.repository;

import com.sportrealm.domain.OrganizationMemberEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationMemberRepository
    extends JpaRepository<OrganizationMemberEntity, Long> {
  List<OrganizationMemberEntity> findByUserId(Long userId);

  Optional<OrganizationMemberEntity> findByOrgIdAndUserId(Long orgId, Long userId);

  List<OrganizationMemberEntity> findByOrgId(Long orgId);
}
