package com.sportrealm.repository;

import com.sportrealm.domain.SportEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SportRepository extends JpaRepository<SportEntity, Long> {
  Optional<SportEntity> findByKeyName(String keyName);
}
