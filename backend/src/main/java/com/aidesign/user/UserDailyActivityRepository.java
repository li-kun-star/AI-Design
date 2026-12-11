package com.aidesign.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface UserDailyActivityRepository extends JpaRepository<UserDailyActivity, UserDailyActivityId> {

    @Modifying
    @Query(value = "INSERT IGNORE INTO user_daily_activity (active_date, user_id) VALUES (:activeDate, :userId)", nativeQuery = true)
    void recordActivityIgnore(@Param("activeDate") LocalDate activeDate, @Param("userId") Long userId);

    @Query("SELECT COUNT(DISTINCT a.userId) FROM UserDailyActivity a WHERE a.activeDate >= :startDate AND a.activeDate <= :endDate")
    long countDistinctUsersInRange(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    @Query("SELECT a.activeDate, COUNT(a.userId) FROM UserDailyActivity a WHERE a.activeDate >= :startDate AND a.activeDate <= :endDate GROUP BY a.activeDate ORDER BY a.activeDate ASC")
    List<Object[]> countDailyDauInRange(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    long countByActiveDate(LocalDate activeDate);
}
