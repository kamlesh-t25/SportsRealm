package com.sportrealm.repository;

import com.sportrealm.domain.MatchOfficialEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchOfficialRepository extends JpaRepository<MatchOfficialEntity, Long> {
  List<MatchOfficialEntity> findByMatchId(Long matchId);

  Optional<MatchOfficialEntity> findByMatchIdAndUserId(Long matchId, Long userId);

  boolean existsByMatchIdAndUserId(Long matchId, Long userId);

  List<MatchOfficialEntity> findByUserId(Long userId);

  void deleteByMatchIdAndRole(Long matchId, String role);
}
