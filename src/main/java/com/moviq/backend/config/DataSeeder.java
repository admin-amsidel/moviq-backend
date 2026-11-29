/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.config;

import com.moviq.backend.entity.AppUser;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.Company;
import com.moviq.backend.entity.Role;
import com.moviq.backend.repository.AppUserRepository;
import com.moviq.backend.repository.BrandRepository;
import com.moviq.backend.repository.CompanyRepository;
import com.moviq.backend.security.TenantContext;
import com.moviq.backend.service.MenuAccessService;
import com.moviq.backend.validation.PasswordPolicy;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * First start only (no company yet): creates the company, its first brand and its owner (the {@code admin} sign-in,
 * who sees every brand and every menu), the default menus per user category, then, if enabled, demo data that walks
 * through every workflow in two brands so each screen has something to show.
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class DataSeeder implements ApplicationRunner {

    private final CompanyRepository companies;
    private final BrandRepository brands;
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate tx;
    private final DemoDataService demoData;
    private final MenuAccessService menuAccess;
    private final com.moviq.backend.service.ConfigService config;
    private final com.moviq.backend.service.StationService stations;
    private final AppProperties props;

    @Override
    public void run(ApplicationArguments args) {
        if (companies.count() > 0) {
            return;
        }
        AppProperties.Bootstrap boot = props.bootstrap();
        String adminPassword = boot.adminPassword();
        boolean generated = adminPassword == null || adminPassword.isBlank();
        if (generated) {
            adminPassword = PasswordPolicy.generate();
        }
        String password = adminPassword;
        Company company = tx.execute(status -> {
            Company c = new Company();
            c.setCode(boot.companyCode());
            c.setName(boot.companyName());
            c.setLegalName(boot.companyName() + " Pvt Ltd");
            c.setCountry("India");
            c.setCity("Mumbai");
            c.setCurrency(props.finance().currency());
            return companies.save(c);
        });
        UUID companyId = company.getId();
        // brand rows are stamped with the company, so they are saved in a transaction opened as that company
        UUID mainBrand = TenantContext.callAs(companyId, () -> tx.execute(status -> {
            Brand b = new Brand();
            b.setCode("MAIN");
            b.setName(boot.companyName());
            b.setCategory("Freight & warehousing");
            b.setCurrency(props.finance().currency());
            b.setTimeZone("Asia/Kolkata");
            return brands.save(b).getId();
        }));
        AppUser owner = tx.execute(status -> {
            AppUser u = new AppUser();
            u.setCompanyId(companyId);
            u.setUsername(boot.adminUsername());
            u.setFullName("Company Owner");
            u.setRole(Role.OWNER);
            u.setPasswordHash(passwordEncoder.encode(password));
            u.setMustChangePassword(true);
            return users.save(u);
        });
        menuAccess.seedDefaults(companyId);
        config.seedDefaults(companyId);
        stations.seedDefaults(companyId, mainBrand);
        log.warn("Created company {} with brand MAIN and owner '{}'{}", boot.companyCode(), boot.adminUsername(),
                generated ? " with generated password: " + password + " (change it at first sign-in)" : "");

        if (boot.demoData()) {
            log.info("Loading demo data (one time, may take a minute against a remote database)...");
            asOwner(owner, () -> demoData.load(companyId, mainBrand));
            menuAccess.reload();
            log.info("Demo data loaded");
        }
    }

    /** Runs as the company's owner so services see a signed-in user, every brand and the right company. */
    private void asOwner(AppUser owner, Runnable work) {
        Jwt jwt = Jwt.withTokenValue("seed").header("alg", "none")
                .subject(owner.getId().toString())
                .claim("username", "system")
                .claim("name", "System")
                .claim("cid", owner.getCompanyId().toString())
                .claim("role", Role.OWNER.name())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600))
                .build();
        var auth = new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_OWNER")), "system");
        SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            TenantContext.runAs(owner.getCompanyId(), work);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
