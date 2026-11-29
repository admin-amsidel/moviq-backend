/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.config;

import com.moviq.backend.security.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.hibernate.Session;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.sql.PreparedStatement;

/**
 * Tells the database who is making each change, for the audit trail (V9__audit_trail.sql): when a transaction that may
 * write begins, the signed-in user, their company, the request and the client's address are set as transaction-local
 * settings (set_config(..., true)), which the audit trigger reads. Being local to the transaction, they never leak to
 * the next user of a pooled connection. Work without a signed-in user (start-up, schedules) is recorded as "system".
 */
@Configuration
public class AuditTrailConfig {

    @Bean
    PlatformTransactionManager transactionManager(EntityManagerFactory emf) {
        return new JpaTransactionManager(emf) {
            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {
                super.doBegin(transaction, definition);
                if (!definition.isReadOnly()) {
                    tag(EntityManagerFactoryUtils.getTransactionalEntityManager(emf));
                }
            }
        };
    }

    /** Who, from where: the settings the audit trigger reads. */
    record Actor(String username, String userId, String companyId, String request, String clientIp) {

        static Actor current() {
            String username = "system";
            String userId = null;
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
                username = jwt.getClaimAsString("username");
                userId = jwt.getSubject();
            } else if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                username = auth.getName();
            }
            String request = null;
            String ip = null;
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
                HttpServletRequest r = attrs.getRequest();
                request = r.getMethod() + " " + r.getRequestURI();
                String forwarded = r.getHeader("X-Forwarded-For");
                ip = forwarded != null && !forwarded.isBlank() ? forwarded.split(",")[0].trim() : r.getRemoteAddr();
                if (auth == null || "system".equals(username)) username = "anonymous";
            }
            String company = TenantContext.current().map(Object::toString).orElse(null);
            return new Actor(username, userId, company, request, ip);
        }
    }

    private static void tag(EntityManager em) {
        if (em == null) return;
        Actor a = Actor.current();
        em.unwrap(Session.class).doWork(connection -> {
            try (PreparedStatement s = connection.prepareStatement(
                    "select set_config('moviq.username', ?, true), set_config('moviq.user_id', ?, true),"
                            + " set_config('moviq.company_id', ?, true), set_config('moviq.request', ?, true),"
                            + " set_config('moviq.client_ip', ?, true)")) {
                s.setString(1, a.username());
                s.setString(2, a.userId() == null ? "" : a.userId());
                s.setString(3, a.companyId() == null ? "" : a.companyId());
                s.setString(4, a.request() == null ? "" : a.request());
                s.setString(5, a.clientIp() == null ? "" : a.clientIp());
                s.execute();
            }
        });
    }
}
