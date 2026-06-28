package com.sportrealm.repository;

import com.sportrealm.domain.TournamentTeamEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TournamentTeamRepository extends JpaRepository<TournamentTeamEntity, Long> {
  List<TournamentTeamEntity> findByTournamentId(Long tournamentId);

  boolean existsByTournamentIdAndTeamId(Long tournamentId, Long teamId);

  java.util.Optional<TournamentTeamEntity> findByTournamentIdAndTeamId(
      Long tournamentId, Long teamId);

  List<TournamentTeamEntity> findByTeamId(Long teamId);
}
