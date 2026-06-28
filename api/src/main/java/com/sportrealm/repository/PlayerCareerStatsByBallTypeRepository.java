package com.sportrealm.repository;

import com.sportrealm.domain.BallType;
import com.sportrealm.domain.PlayerCareerStatsByBallTypeEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerCareerStatsByBallTypeRepository
    extends JpaRepository<PlayerCareerStatsByBallTypeEntity, Long> {
  Optional<PlayerCareerStatsByBallTypeEntity> findByPlayerIdAndBallType(
      Long playerId, BallType ballType);

  List<PlayerCareerStatsByBallTypeEntity> findAllByPlayerId(Long playerId);

  void deleteByPlayerId(Long playerId);
}
