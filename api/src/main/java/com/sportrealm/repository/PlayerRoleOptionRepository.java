package com.sportrealm.repository;

import com.sportrealm.domain.PlayerRoleOptionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerRoleOptionRepository extends JpaRepository<PlayerRoleOptionEntity, Long> {
  List<PlayerRoleOptionEntity> findByCategoryOrderBySortOrderAscLabelAsc(String category);

  List<PlayerRoleOptionEntity> findAllByOrderByCategoryAscSortOrderAscLabelAsc();

  boolean existsByCategoryAndCode(String category, String code);

  Optional<PlayerRoleOptionEntity> findByCategoryAndCode(String category, String code);
}
