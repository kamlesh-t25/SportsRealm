package com.sportrealm.repository;

import com.sportrealm.domain.PlayerRecentPerformanceEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerRecentPerformanceRepository
    extends JpaRepository<PlayerRecentPerformanceEntity, Long> {
  List<PlayerRecentPerformanceEntity> findTop5ByPlayerIdOrderByPlayedAtDesc(Long playerId);

  void deleteByMatchId(Long matchId);

  void deleteByPlayerId(Long playerId);
}
