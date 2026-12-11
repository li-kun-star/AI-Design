package com.aidesign.admin;

import com.aidesign.admin.dto.WorkReviewRequest;
import com.aidesign.work.ReviewStatus;
import com.aidesign.work.dto.WorkDto;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/works")
public class AdminWorkReviewController {

    private final AdminWorkReviewService adminWorkReviewService;

    public AdminWorkReviewController(AdminWorkReviewService adminWorkReviewService) {
        this.adminWorkReviewService = adminWorkReviewService;
    }

    @GetMapping
    public List<WorkDto> listWorks(
            @RequestParam(value = "reviewStatus", defaultValue = "PENDING") ReviewStatus reviewStatus) {
        return adminWorkReviewService.listWorks(reviewStatus);
    }

    @PostMapping("/{id}/review")
    public WorkDto review(@PathVariable Long id, @Valid @RequestBody WorkReviewRequest request) {
        return adminWorkReviewService.review(id, request);
    }
}
