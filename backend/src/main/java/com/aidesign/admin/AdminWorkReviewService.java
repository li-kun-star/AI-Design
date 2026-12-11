package com.aidesign.admin;

import com.aidesign.admin.dto.WorkReviewRequest;
import com.aidesign.common.exception.DomainException;
import com.aidesign.work.ReviewStatus;
import com.aidesign.work.Work;
import com.aidesign.work.WorkRepository;
import com.aidesign.work.WorkService;
import com.aidesign.work.dto.WorkDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class AdminWorkReviewService {

    private final WorkRepository workRepository;
    private final WorkService workService;

    public AdminWorkReviewService(WorkRepository workRepository, WorkService workService) {
        this.workRepository = workRepository;
        this.workService = workService;
    }

    @Transactional(readOnly = true)
    public List<WorkDto> listWorks(ReviewStatus reviewStatus) {
        if (reviewStatus == ReviewStatus.PRIVATE) {
            throw DomainException.badRequest("INVALID_REVIEW_STATUS",
                    "PRIVATE works are not part of the moderation queue");
        }
        return workService.toDtos(workRepository.findByReviewStatusOrderByCreatedAtDescIdDesc(reviewStatus));
    }

    @Transactional
    public WorkDto review(Long workId, WorkReviewRequest request) {
        Work work = workRepository.findById(workId)
                .orElseThrow(() -> DomainException.notFound("WORK_NOT_FOUND", "Work not found"));
        if (work.getReviewStatus() != ReviewStatus.PENDING) {
            throw DomainException.badRequest("INVALID_REVIEW_TRANSITION",
                    "Only PENDING works can be reviewed (current status: " + work.getReviewStatus() + ")");
        }

        switch (request.decision()) {
            case APPROVED -> {
                work.setReviewStatus(ReviewStatus.APPROVED);
                work.setRejectReason(null);
                work.setPublishedAt(Instant.now());
            }
            case REJECTED -> {
                String reason = request.rejectReason() == null ? "" : request.rejectReason().trim();
                if (reason.isEmpty()) {
                    throw DomainException.badRequest("REJECT_REASON_REQUIRED",
                            "A reject reason of 1-200 characters is required when rejecting a work");
                }
                work.setReviewStatus(ReviewStatus.REJECTED);
                work.setRejectReason(reason);
            }
            default -> throw DomainException.badRequest("INVALID_REVIEW_DECISION",
                    "Decision must be APPROVED or REJECTED");
        }

        return workService.toDto(workRepository.save(work));
    }
}
