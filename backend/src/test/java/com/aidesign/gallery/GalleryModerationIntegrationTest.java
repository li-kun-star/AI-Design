package com.aidesign.gallery;

import com.aidesign.admin.AdminWorkReviewService;
import com.aidesign.admin.dto.WorkReviewRequest;
import com.aidesign.common.exception.DomainException;
import com.aidesign.gallery.GalleryService.GalleryCategory;
import com.aidesign.gallery.GalleryService.GalleryPageResponse;
import com.aidesign.gallery.GalleryService.GallerySort;
import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.aidesign.work.ReviewStatus;
import com.aidesign.work.TextCategory;
import com.aidesign.work.WorkRepository;
import com.aidesign.work.WorkService;
import com.aidesign.work.dto.TextCreativeSaveRequest;
import com.aidesign.work.dto.WorkDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GalleryModerationIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private WorkService workService;

    @Autowired
    private GalleryService galleryService;

    @Autowired
    private AdminWorkReviewService adminWorkReviewService;

    @Autowired
    private WorkRepository workRepository;

    @Test
    void pendingWorkStaysHiddenUntilApprovedThenAppearsInGallery() {
        User author = createUser("gallery_author", 20);
        WorkDto work = workService.saveTextWork(author.getId(), new TextCreativeSaveRequest(
                "夜色灵感", TextCategory.STORY, List.of("夜色", "灵感"), "城市夜色里的灵感故事。"));

        WorkDto pending = workService.submitForReview(author.getId(), work.id());
        assertThat(pending.reviewStatus()).isEqualTo(ReviewStatus.PENDING);
        assertThat(approvedGallery().totalElements()).isZero();

        WorkDto approved = adminWorkReviewService.review(
                work.id(), new WorkReviewRequest(ReviewStatus.APPROVED, null));

        assertThat(approved.reviewStatus()).isEqualTo(ReviewStatus.APPROVED);
        assertThat(approved.publishedAt()).isNotNull();
        assertThat(approved.rejectReason()).isNull();

        GalleryPageResponse gallery = approvedGallery();
        assertThat(gallery.totalElements()).isEqualTo(1);
        assertThat(gallery.items().get(0).id()).isEqualTo(work.id());
        assertThat(gallery.items().get(0).authorNickname()).isEqualTo(author.getNickname());
    }

    @Test
    void rejectionRequiresReasonAndKeepsWorkOutOfTheGallery() {
        User author = createUser("gallery_rejected", 20);
        WorkDto work = workService.saveTextWork(author.getId(), new TextCreativeSaveRequest(
                "待驳回作品", TextCategory.COPYWRITING, List.of("文案"), "这是一段待审核的文案内容。"));
        workService.submitForReview(author.getId(), work.id());

        assertThatThrownBy(() -> adminWorkReviewService.review(
                work.id(), new WorkReviewRequest(ReviewStatus.REJECTED, "  ")))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("reject reason");

        WorkDto rejected = adminWorkReviewService.review(
                work.id(), new WorkReviewRequest(ReviewStatus.REJECTED, "内容与公开规范不符"));

        assertThat(rejected.reviewStatus()).isEqualTo(ReviewStatus.REJECTED);
        assertThat(rejected.rejectReason()).isEqualTo("内容与公开规范不符");
        assertThat(approvedGallery().totalElements()).isZero();
    }

    @Test
    void onlyPendingWorksCanBeReviewed() {
        User author = createUser("gallery_transition", 20);
        WorkDto work = workService.saveTextWork(author.getId(), new TextCreativeSaveRequest(
                "未投稿作品", TextCategory.STORY, List.of("测试"), "尚未投稿至画廊。"));

        assertThatThrownBy(() -> adminWorkReviewService.review(
                work.id(), new WorkReviewRequest(ReviewStatus.APPROVED, null)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Only PENDING works");

        assertThat(workRepository.findById(work.id()).orElseThrow().getReviewStatus())
                .isEqualTo(ReviewStatus.PRIVATE);
    }

    private GalleryPageResponse approvedGallery() {
        return galleryService.listApprovedWorks(GalleryCategory.ALL, GallerySort.LATEST, 0, 20, null);
    }
}
