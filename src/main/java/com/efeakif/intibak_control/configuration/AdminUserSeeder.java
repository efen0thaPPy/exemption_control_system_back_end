package com.efeakif.intibak_control.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.efeakif.intibak_control.entity.User;
import com.efeakif.intibak_control.enums.Role;
import com.efeakif.intibak_control.repository.UserRepo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminUserSeeder implements CommandLineRunner {

    private final UserRepo userRepo;
    private final PasswordEncoder passwordEncoder;

    @Value("${admin.username}")
    private String adminUsername;

    @Value("${admin.password}")
    private String adminPassword;

    @Value("${admin.fullname}")
    private String adminFullName;

    @Override
    public void run(String... args) {
        if (userRepo.existsByUsername(adminUsername)) {
            return;
        }

        if (adminPassword == null || adminPassword.isBlank()) {
            log.warn(
                    "No initial admin user found and ADMIN_PASSWORD is not set. Set ADMIN_PASSWORD in .env to bootstrap '{}'.",
                    adminUsername);
            return;
        }

        User admin = User.builder()
                .username(adminUsername)
                .password(passwordEncoder.encode(adminPassword))
                .fullName(adminFullName)
                .role(Role.ADMIN)
                .enabled(true)
                .build();

        userRepo.save(admin);
        log.info("Bootstrapped initial ADMIN user '{}'", adminUsername);
    }
}
