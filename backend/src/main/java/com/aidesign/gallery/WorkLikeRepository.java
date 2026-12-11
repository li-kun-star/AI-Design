package com.aidesign.gallery;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface WorkLikeRepository extends JpaRepository<WorkLike, Long> {

    boolean existsByWorkIdAndUserId(Long workId, Long userId);

    @Query("SELECT l.workId FROM WorkLike l WHERE l.userId = :userId AND l.workId IN :workIds")
    List<Long> findLikedWorkIds(@Param("userId") Long userId, @Param("workIds") Collection<Long> workIds);

    @Modifying
    @Query("DELETE FROM WorkLike l WHERE l.workId = :workId AND l.userId = :userId")
    int deleteByWorkIdAndUserId(@Param("workId") Long workId, @Param("userId") Long userId);
}
