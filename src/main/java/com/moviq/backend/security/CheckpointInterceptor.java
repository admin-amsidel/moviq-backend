/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.security;

import com.moviq.backend.exception.ApiException;
import com.moviq.backend.service.MenuAccessService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Refuses (403) an API marked with {@link Checkpoint} when the signed-in person has none of its menus, so a menu hidden in
 * the portal cannot be used by calling the API directly. Also takes the brand an all-brands user picked at the top of the
 * portal (header X-Brand-Id) for the rest of the request. Runs after Spring Security has signed them in.
 */
@Component
@RequiredArgsConstructor
public class CheckpointInterceptor implements HandlerInterceptor {

    private final MenuAccessService menuAccess;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        BrandContext.pick(null);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean signedIn = auth != null && auth.getPrincipal() instanceof Jwt;
        if (signedIn && BrandContext.bound().isEmpty()) {
            String picked = request.getHeader(BrandContext.HEADER);
            if (picked != null && !picked.isBlank()) {
                try {
                    BrandContext.pick(UUID.fromString(picked.strip()));
                } catch (IllegalArgumentException e) {
                    throw ApiException.badRequest("Unknown brand");
                }
            }
        }
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        Checkpoint checkpoint = method.getMethodAnnotation(Checkpoint.class);
        if (checkpoint == null) {
            checkpoint = method.getBeanType().getAnnotation(Checkpoint.class);
        }
        if (checkpoint == null) {
            return true;
        }
        if (!signedIn || !menuAccess.can(CurrentUser.get(), checkpoint.value())) {
            throw ApiException.forbidden("You do not have access to this menu. Ask your admin.");
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        BrandContext.pick(null);
    }
}
