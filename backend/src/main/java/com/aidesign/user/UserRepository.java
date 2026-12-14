package com.aidesign.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    @Modifying
    @Query("UPDATE User u SET u.credits = u.credits - :amount WHERE u.id = :userId AND u.credits >= :amount AND u.status = com.aidesign.user.AccountStatus.ACTIVE")
    int deductCreditsAtomically(@Param("userId") Long userId, @Param("amount") int amount);

    @Modifying
    @Query("UPDATE User u SET u.credits = CASE WHEN u.credits >= :amount THEN u.credits - :amount ELSE 0 END WHERE u.id = :userId")
    int deductCreditsUpToAvailable(@Param("userId") Long userId, @Param("amount") int amount);

    @Modifying
    @Query("UPDATE User u SET u.credits = u.credits + :amount WHERE u.id = :userId")
    int addCreditsAtomically(@Param("userId") Long userId, @Param("amount") int amount);

    @Modifying
    @Query("UPDATE User u SET u.lastActiveAt = :now WHERE u.id = :userId")
    int updateLastActiveAt(@Param("userId") Long userId, @Param("now") Instant now);

    @Query("""
            SELECT u FROM User u
            WHERE (:keyword IS NULL OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%')) OR LOWER(u.nickname) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:status IS NULL OR u.status = :status)
            ORDER BY u.createdAt DESC, u.id DESC
            """)
    List<User> searchUsers(@Param("keyword") String keyword, @Param("status") AccountStatus status);
}
