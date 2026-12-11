package com.aidesign.work;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface WorkRepository extends JpaRepository<Work, Long> {

    List<Work> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    List<Work> findByUserIdAndWorkTypeOrderByCreatedAtDescIdDesc(Long userId, WorkType workType);

    List<Work> findByReviewStatusOrderByCreatedAtDescIdDesc(ReviewStatus reviewStatus);

    Page<Work> findByReviewStatusAndWorkTypeIn(
            ReviewStatus reviewStatus,
            Collection<WorkType> workTypes,
            Pageable pageable);

    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant start, Instant end);

    @Modifying
    @Query("UPDATE Work w SET w.likeCount = w.likeCount + 1 WHERE w.id = :workId")
    int incrementLikeCount(@Param("workId") Long workId);

    @Modifying
    @Query("UPDATE Work w SET w.likeCount = CASE WHEN w.likeCount > 0 THEN w.likeCount - 1 ELSE 0 END WHERE w.id = :workId")
    int decrementLikeCount(@Param("workId") Long workId);

    @Modifying
    @Query("UPDATE Work w SET w.commentCount = w.commentCount + 1 WHERE w.id = :workId")
    int incrementCommentCount(@Param("workId") Long workId);
}
