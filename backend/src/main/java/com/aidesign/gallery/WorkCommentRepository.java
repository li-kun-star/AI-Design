package com.aidesign.gallery;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkCommentRepository extends JpaRepository<WorkComment, Long> {

    List<WorkComment> findByWorkIdOrderByCreatedAtAscIdAsc(Long workId);
}
