package com.sportrealm.repository;

import com.sportrealm.domain.TournamentSquadEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TournamentSquadRepository extends JpaRepository<TournamentSquadEntity, Long> {
  List<TournamentSquadEntity> findByTournamentIdAndTeamId(Long tournamentId, Long teamId);

  List<TournamentSquadEntity> findByTournamentId(Long tournamentId);

  boolean existsByTournamentIdAndTeamIdAndPlayerId(
      Long tournamentId, Long teamId, Long playerId);

  java.util.Optional<TournamentSquadEntity> findByTournamentIdAndPlayerId(
      Long tournamentId, Long playerId);
}
