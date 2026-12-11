package com.aidesign.auth;

import com.aidesign.user.AccountStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final String initUsername;
    private final String initPassword;

    public AdminBootstrapRunner(
            AdminRepository adminRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.init-username:admin}") String initUsername,
            @Value("${app.admin.init-password:Admin@123456}") String initPassword) {
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
        this.initUsername = initUsername;
        this.initPassword = initPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminRepository.findByUsername(initUsername).isEmpty()) {
            Admin admin = new Admin();
            admin.setUsername(initUsername);
            admin.setPasswordHash(passwordEncoder.encode(initPassword));
            admin.setStatus(AccountStatus.ACTIVE);
            adminRepository.save(admin);
        }
    }
}
