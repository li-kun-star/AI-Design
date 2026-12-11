package com.aidesign.admin;

import com.aidesign.payment.PackageStatus;
import com.aidesign.payment.RechargeOrderRepository;
import com.aidesign.payment.RechargePackage;
import com.aidesign.payment.RechargePackageRepository;
import com.aidesign.payment.RechargeService;
import com.aidesign.payment.dto.RechargeOrderDto;
import com.aidesign.style.dto.StyleTemplateDto;
import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.aidesign.user.dto.UserProfile;
import com.aidesign.work.ReviewStatus;
import com.aidesign.work.TextCategory;
import com.aidesign.work.WorkService;
import com.aidesign.work.dto.TextCreativeSaveRequest;
import com.aidesign.work.dto.WorkDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AdminApiIntegrationTest extends IntegrationTestSupport {

    private final RestTemplate patchClient = new RestTemplate(new JdkClientHttpRequestFactory());

    @Autowired
    private WorkService workService;

    @Autowired
    private RechargeService rechargeService;

    @Autowired
    private RechargePackageRepository rechargePackageRepository;

    @Autowired
    private RechargeOrderRepository rechargeOrderRepository;

    @Test
    void adminCanSearchUsersAndToggleTheirStatus() {
        User user = createUser("admin_api_user", 20);

        ResponseEntity<UserProfile[]> users = adminGet("/api/admin/users?keyword=" + user.getUsername(),
                UserProfile[].class);
        assertThat(users.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(users.getBody()).hasSize(1);
        assertThat(users.getBody()[0].username()).isEqualTo(user.getUsername());

        ResponseEntity<UserProfile> disabled = patchClient.exchange(
                url("/api/admin/users/" + user.getId() + "/status"),
                HttpMethod.PATCH,
                new HttpEntity<>(Map.of("status", "DISABLED"), adminHeaders()),
                UserProfile.class);
        assertThat(disabled.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(disabled.getBody().status()).isEqualTo(com.aidesign.user.AccountStatus.DISABLED);

        ResponseEntity<UserProfile> enabled = patchClient.exchange(
                url("/api/admin/users/" + user.getId() + "/status"),
                HttpMethod.PATCH,
                new HttpEntity<>(Map.of("status", "ACTIVE"), adminHeaders()),
                UserProfile.class);
        assertThat(enabled.getBody().status()).isEqualTo(com.aidesign.user.AccountStatus.ACTIVE);
    }

    @Test
    void adminReviewsPendingWorkAndItAppearsInTheGallery() {
        User author = createUser("admin_api_author", 20);
        WorkDto work = workService.saveTextWork(author.getId(), new TextCreativeSaveRequest(
                "待审核的画廊作品", TextCategory.STORY, List.of("审核"), "这是一段用于审核流程验证的正文。"));
        workService.submitForReview(author.getId(), work.id());

        ResponseEntity<WorkDto[]> pending = adminGet("/api/admin/works?reviewStatus=PENDING", WorkDto[].class);
        assertThat(pending.getBody()).hasSize(1);
        assertThat(pending.getBody()[0].id()).isEqualTo(work.id());

        ResponseEntity<WorkDto> approved = adminExchange(
                "/api/admin/works/" + work.id() + "/review",
                HttpMethod.POST,
                Map.of("decision", "APPROVED"),
                WorkDto.class);
        assertThat(approved.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(approved.getBody().reviewStatus()).isEqualTo(ReviewStatus.APPROVED);
        assertThat(approved.getBody().publishedAt()).isNotNull();

        ResponseEntity<String> gallery = restTemplate.getForEntity(url("/api/gallery/works"), String.class);
        assertThat(gallery.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(gallery.getBody()).contains("待审核的画廊作品");
    }

    @Test
    void adminCreatesAndDisablesStyleTemplates() {
        ResponseEntity<StyleTemplateDto[]> initial = adminGet("/api/admin/styles", StyleTemplateDto[].class);
        int initialCount = initial.getBody().length;

        ResponseEntity<StyleTemplateDto> created = adminExchange(
                "/api/admin/styles",
                HttpMethod.POST,
                Map.of(
                        "name", "测试风格模板",
                        "coverImageUrl", "/api/files/covers/cyber-neon.svg",
                        "stylePrompt", "测试用风格提示",
                        "sortOrder", 99,
                        "status", "ENABLED"
                ),
                StyleTemplateDto.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().name()).isEqualTo("测试风格模板");

        ResponseEntity<StyleTemplateDto> disabled = adminExchange(
                "/api/admin/styles/" + created.getBody().id(),
                HttpMethod.PUT,
                Map.of(
                        "name", "测试风格模板",
                        "coverImageUrl", "/api/files/covers/cyber-neon.svg",
                        "stylePrompt", "测试用风格提示",
                        "sortOrder", 99,
                        "status", "DISABLED"
                ),
                StyleTemplateDto.class);
        assertThat(disabled.getBody().status().name()).isEqualTo("DISABLED");

        ResponseEntity<StyleTemplateDto[]> all = adminGet("/api/admin/styles", StyleTemplateDto[].class);
        assertThat(all.getBody()).hasSize(initialCount + 1);
    }

    @Test
    void adminSearchesOrdersByStatusUserAndDateRange() {
        User user = createUser("admin_api_order", 20);
        RechargePackage pkg = rechargePackageRepository
                .findByStatusOrderBySortOrderAscIdAsc(PackageStatus.ENABLED)
                .stream()
                .findFirst()
                .orElseThrow();
        String orderNo = rechargeService.createOrder(user.getId(), pkg.getId()).order().orderNo();

        ResponseEntity<RechargeOrderDto[]> byStatus = adminGet("/api/admin/orders?status=PENDING",
                RechargeOrderDto[].class);
        assertThat(byStatus.getBody()).hasSize(1);
        assertThat(byStatus.getBody()[0].orderNo()).isEqualTo(orderNo);

        ResponseEntity<RechargeOrderDto[]> byUsername = adminGet(
                "/api/admin/orders?username=" + user.getUsername(), RechargeOrderDto[].class);
        assertThat(byUsername.getBody()).hasSize(1);

        ResponseEntity<RechargeOrderDto[]> byDate = adminGet(
                "/api/admin/orders?startDate=" + LocalDate.now() + "&endDate=" + LocalDate.now(),
                RechargeOrderDto[].class);
        assertThat(byDate.getBody()).hasSize(1);

        ResponseEntity<RechargeOrderDto[]> noMatch = adminGet(
                "/api/admin/orders?orderNo=NOT-EXISTS", RechargeOrderDto[].class);
        assertThat(noMatch.getBody()).isEmpty();
        assertThat(rechargeOrderRepository.findAll()).hasSize(1);
    }

    @Test
    void adminSessionVerificationAndLoginWithStaleBearerHeader() {
        ResponseEntity<Map> meOk = adminGet("/api/admin/auth/me", Map.class);
        assertThat(meOk.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(meOk.getBody()).containsEntry("username", "admin");

        HttpHeaders staleHeaders = new HttpHeaders();
        staleHeaders.setBearerAuth("expired.or.invalid.token");
        staleHeaders.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> meInvalid = restTemplate.exchange(
                url("/api/admin/auth/me"),
                HttpMethod.GET,
                new HttpEntity<>(staleHeaders),
                String.class);
        assertThat(meInvalid.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(meInvalid.getBody()).contains("INVALID_TOKEN");

        ResponseEntity<Map> loginWithStaleHeader = restTemplate.exchange(
                url("/api/admin/auth/login"),
                HttpMethod.POST,
                new HttpEntity<>(Map.of("username", "admin", "password", "Admin@123456"), staleHeaders),
                Map.class);
        assertThat(loginWithStaleHeader.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(loginWithStaleHeader.getBody()).containsKey("token");

        ResponseEntity<String> galleryWithStaleHeader = restTemplate.exchange(
                url("/api/gallery/works"),
                HttpMethod.GET,
                new HttpEntity<>(staleHeaders),
                String.class);
        assertThat(galleryWithStaleHeader.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private <T> ResponseEntity<T> adminGet(String path, Class<T> responseType) {
        return adminExchange(path, HttpMethod.GET, null, responseType);
    }

    private <T> ResponseEntity<T> adminExchange(
            String path,
            HttpMethod method,
            Object body,
            Class<T> responseType) {
        return restTemplate.exchange(url(path), method, new HttpEntity<>(body, adminHeaders()), responseType);
    }

    private HttpHeaders adminHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(adminToken());
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
