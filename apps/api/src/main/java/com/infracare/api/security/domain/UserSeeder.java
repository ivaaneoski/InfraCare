package com.infracare.api.security.domain;

import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.contracts.Role;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class UserSeeder implements ApplicationRunner {

    private final UserService userService;
    private final InfraCareProperties properties;

    public UserSeeder(UserService userService, InfraCareProperties properties) {
        this.userService = userService;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        InfraCareProperties.SeedProperties seed = properties.seed();
        if (seed == null) {
            return;
        }
        userService.ensureSeedUser(
                "admin",
                seed.adminPassword(),
                "Platform Admin",
                "admin@infracare.local",
                Role.ADMIN);
        userService.ensureSeedUser(
                "e.lead", seed.leadPassword(), "Elena Lead", "lead@infracare.local", Role.LEAD);
        userService.ensureSeedUser(
                "e.eng",
                seed.engineerPassword(),
                "Evan Engineer",
                "engineer@infracare.local",
                Role.ENGINEER);
        userService.ensureSeedUser(
                "viewer",
                seed.viewerPassword(),
                "Demo Viewer",
                "viewer@infracare.local",
                Role.VIEWER);
    }
}
