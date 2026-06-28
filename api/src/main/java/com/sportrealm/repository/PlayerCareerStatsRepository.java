package com.sportrealm.repository;

import com.sportrealm.domain.PlayerCareerStatsEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerCareerStatsRepository extends JpaRepository<PlayerCareerStatsEntity, Long> {
  Optional<PlayerCareerStatsEntity> findByPlayerId(Long playerId);
}
