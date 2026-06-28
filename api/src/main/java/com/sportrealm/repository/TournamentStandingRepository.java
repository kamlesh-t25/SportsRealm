package com.sportrealm.repository;

import com.sportrealm.domain.TournamentStandingEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TournamentStandingRepository
    extends JpaRepository<TournamentStandingEntity, Long> {
  List<TournamentStandingEntity> findByTournamentIdOrderByPointsDescNrrDesc(Long tournamentId);

  Optional<TournamentStandingEntity> findByTournamentIdAndTeamId(
      Long tournamentId, Long teamId);
}
