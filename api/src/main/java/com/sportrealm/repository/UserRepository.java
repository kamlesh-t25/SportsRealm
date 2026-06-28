package com.sportrealm.repository;

import com.sportrealm.domain.UserEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
  Optional<UserEntity> findByEmailIgnoreCase(String email);

  Optional<UserEntity> findByGoogleSub(String googleSub);

  Optional<UserEntity> findByEmailVerificationToken(String token);

  boolean existsByEmailIgnoreCase(String email);

  @Query(
      """
      SELECT u FROM UserEntity u
      WHERE LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))
         OR LOWER(COALESCE(u.displayName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
      ORDER BY u.displayName ASC, u.email ASC
      """)
  Page<UserEntity> searchByEmailOrDisplayNamePage(@Param("q") String q, Pageable pageable);

  @Query(
      """
      SELECT u FROM UserEntity u
      WHERE LOWER(u.email) LIKE LOWER(CONCAT('%', :q, '%'))
         OR LOWER(COALESCE(u.displayName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
      ORDER BY u.displayName ASC, u.email ASC
      """)
  List<UserEntity> searchByEmailOrDisplayName(@Param("q") String q, org.springframework.data.domain.Pageable pageable);
}
