package com.sportrealm.repository;

import com.sportrealm.domain.MatchEntity;
import com.sportrealm.domain.MatchEntity.MatchStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchRepository extends JpaRepository<MatchEntity, Long> {
  List<MatchEntity> findByTournamentIdOrderByMatchNumberAsc(Long tournamentId);

  List<MatchEntity> findByStatus(MatchStatus status);

  List<MatchEntity> findByStatusIn(List<MatchStatus> statuses);

  List<MatchEntity> findByTournamentIdAndStatusIn(Long tournamentId, List<MatchStatus> statuses);

  @Query(
      "SELECT m FROM MatchEntity m JOIN TournamentEntity t ON t.id = m.tournamentId"
          + " WHERE t.status <> 'DRAFT'"
          + " ORDER BY m.scheduledAt DESC NULLS LAST, m.matchNumber DESC")
  List<MatchEntity> findPublicMatches();

  @Query(
      "SELECT m FROM MatchEntity m WHERE m.homeTeamId IN :teamIds OR m.awayTeamId IN :teamIds"
          + " ORDER BY m.scheduledAt ASC NULLS LAST, m.matchNumber ASC")
  List<MatchEntity> findInvolvingTeams(@Param("teamIds") Collection<Long> teamIds);

  List<MatchEntity> findByTournamentIdAndFinalizedAtIsNotNullOrderByMatchNumberAsc(Long tournamentId);

  List<MatchEntity> findByStatusAndFinalizedAtIsNull(MatchStatus status);

  List<MatchEntity> findByStatusAndMotmPlayerIdIsNull(MatchStatus status);

  List<MatchEntity> findByStatusAndMotmPlayerIdIsNullAndFinalizedAtIsNotNull(MatchStatus status);

  List<MatchEntity> findByFinalizedAtIsNotNullOrderByScheduledAtAscMatchNumberAsc();

  @Query(
      "SELECT m FROM MatchEntity m WHERE m.motmPlayerId IN :playerIds AND m.finalizedAt IS NOT NULL"
          + " ORDER BY m.finalizedAt DESC, m.matchNumber DESC")
  Page<MatchEntity> findAwardsByMotmPlayerIds(
      @Param("playerIds") Collection<Long> playerIds, Pageable pageable);
}
