package com.aidesign.support;

import com.aidesign.common.security.JwtService;
import com.aidesign.user.AccountStatus;
import com.aidesign.user.User;
import com.aidesign.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class IntegrationTestSupport {

    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.0"))
            .withDatabaseName("ai_design_test")
            .withUsername("test")
            .withPassword("test");

    static {
        MYSQL.start();
    }

    @DynamicPropertySource
    static void registerDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @LocalServerPort
    protected int port;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected JwtService jwtService;

    @Autowired
    protected TestRestTemplate restTemplate;

    @Autowired
    protected ObjectMapper objectMapper;

    @BeforeEach
    void resetTransactionalData() {
        jdbcTemplate.update("DELETE FROM user_daily_activity");
        jdbcTemplate.update("DELETE FROM ai_call_logs");
        jdbcTemplate.update("DELETE FROM session_artifacts");
        jdbcTemplate.update("DELETE FROM session_messages");
        jdbcTemplate.update("DELETE FROM session_attachments");
        jdbcTemplate.update("DELETE FROM creative_sessions");
        jdbcTemplate.update("DELETE FROM work_comments");
        jdbcTemplate.update("DELETE FROM work_likes");
        jdbcTemplate.update("DELETE FROM works");
        jdbcTemplate.update("DELETE FROM recharge_orders");
        jdbcTemplate.update("DELETE FROM users");
    }

    protected User createUser(String username, int credits) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode("secret123"));
        user.setNickname(username);
        user.setCredits(credits);
        user.setStatus(AccountStatus.ACTIVE);
        return userRepository.save(user);
    }

    protected String userToken(User user) {
        return jwtService.generateUserToken(user.getId(), user.getUsername());
    }

    protected String adminToken() {
        return jwtService.generateAdminToken(1L, "admin");
    }
}
