package com.sportrealm.repository;

import com.sportrealm.domain.MatchEventEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchEventRepository extends JpaRepository<MatchEventEntity, Long> {
  List<MatchEventEntity> findByMatchIdOrderBySequenceNumAsc(Long matchId);

  Optional<MatchEventEntity> findByMatchIdAndClientEventId(Long matchId, String clientEventId);

  Optional<MatchEventEntity> findTopByMatchIdOrderBySequenceNumDesc(Long matchId);
}
