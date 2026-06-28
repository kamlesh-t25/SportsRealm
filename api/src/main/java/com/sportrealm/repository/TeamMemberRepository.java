package com.sportrealm.repository;

import com.sportrealm.domain.TeamMemberEntity;
import com.sportrealm.domain.TeamMemberStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TeamMemberRepository extends JpaRepository<TeamMemberEntity, Long> {
  List<TeamMemberEntity> findByTeamIdOrderByCreatedAtAsc(Long teamId);

  List<TeamMemberEntity> findByTeamIdAndStatusOrderByCreatedAtAsc(Long teamId, TeamMemberStatus status);

  Page<TeamMemberEntity> findByTeamIdAndStatusOrderByCreatedAtAsc(
      Long teamId, TeamMemberStatus status, Pageable pageable);

  @Query(
      """
      SELECT m FROM TeamMemberEntity m
      WHERE m.teamId = :teamId AND m.status = :status
      AND (
        :q = ''
        OR EXISTS (
          SELECT 1 FROM UserEntity u WHERE u.id = m.userId AND (
            LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))
            OR LOWER(COALESCE(u.displayName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
          )
        )
      )
      ORDER BY m.createdAt DESC
      """)
  Page<TeamMemberEntity> searchByTeamIdAndStatus(
      @Param("teamId") Long teamId,
      @Param("status") TeamMemberStatus status,
      @Param("q") String q,
      Pageable pageable);

  List<TeamMemberEntity> findByTeamIdInAndStatusOrderByCreatedAtDesc(
      Collection<Long> teamIds, TeamMemberStatus status);

  List<TeamMemberEntity> findByUserIdAndStatusOrderByCreatedAtDesc(Long userId, TeamMemberStatus status);

  Optional<TeamMemberEntity> findByTeamIdAndUserId(Long teamId, Long userId);

  long countByTeamIdAndStatus(Long teamId, TeamMemberStatus status);

  boolean existsByTeamIdAndUserId(Long teamId, Long userId);
}
