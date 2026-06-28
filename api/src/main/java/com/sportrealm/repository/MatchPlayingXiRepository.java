package com.sportrealm.repository;

import com.sportrealm.domain.MatchPlayingXiEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchPlayingXiRepository extends JpaRepository<MatchPlayingXiEntity, Long> {
  List<MatchPlayingXiEntity> findByMatchIdAndTeamIdOrderByPlayerIdAsc(Long matchId, Long teamId);

  List<MatchPlayingXiEntity> findByMatchIdOrderByTeamIdAscPlayerIdAsc(Long matchId);

  void deleteByMatchIdAndTeamId(Long matchId, Long teamId);
}
