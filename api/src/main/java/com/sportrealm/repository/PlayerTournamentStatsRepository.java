package com.sportrealm.repository;

import com.sportrealm.domain.PlayerTournamentStatsEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerTournamentStatsRepository
    extends JpaRepository<PlayerTournamentStatsEntity, Long> {
  Optional<PlayerTournamentStatsEntity> findByTournamentIdAndPlayerId(
      Long tournamentId, Long playerId);

  List<PlayerTournamentStatsEntity> findByTournamentIdOrderByRunsDesc(Long tournamentId);

  List<PlayerTournamentStatsEntity> findByTournamentIdOrderByWicketsDescRunsConcededAsc(
      Long tournamentId);

  List<PlayerTournamentStatsEntity> findByTournamentIdOrderByCatchesDescRunsDesc(Long tournamentId);

  List<PlayerTournamentStatsEntity> findByTournamentId(Long tournamentId);

  List<PlayerTournamentStatsEntity> findByPlayerIdIn(List<Long> playerIds);

  void deleteByTournamentId(Long tournamentId);
}
