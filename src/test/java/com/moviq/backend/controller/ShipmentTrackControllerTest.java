/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.moviq.backend.config.AppProperties;
import com.moviq.backend.config.WebConfig;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.security.CheckpointInterceptor;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import com.moviq.backend.security.SecurityConfig;
import com.moviq.backend.service.MenuAccessService;
import com.moviq.backend.service.ShipmentTrackingService;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Tracking API: the public page needs no sign-in; signed-in tracking needs the tracking or shipments menu. */
@WebMvcTest(ShipmentTrackController.class)
@Import({SecurityConfig.class, WebConfig.class, CheckpointInterceptor.class})
@EnableConfigurationProperties(AppProperties.class)
class ShipmentTrackControllerTest {

    private static final Map<String, Set<String>> MENUS = Map.of(
            "EMPLOYEE", Set.of(Menus.SHIPMENTS),
            "DRIVER", Set.of(Menus.SHIPMENT_UPDATE),
            "CUSTOMER", Set.of(Menus.HOME, Menus.BOOKINGS, Menus.SHIPMENT_TRACK));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ShipmentTrackingService service;

    @MockitoBean
    MenuAccessService menuAccess;

    @BeforeEach
    void menus() {
        when(menuAccess.can(any(CurrentUser.class), any(String[].class))).thenAnswer(inv -> {
            CurrentUser me = inv.getArgument(0);
            if (me.isOwner()) {
                return true;
            }
            Set<String> mine = MENUS.getOrDefault(me.role().name(), Set.of());
            Object[] codes = Arrays.copyOfRange(inv.getArguments(), 1, inv.getArguments().length);
            return Arrays.stream(codes).flatMap(c -> c instanceof String[] a ? Arrays.stream(a) : Stream.of((String) c)).anyMatch(mine::contains);
        });
    }

    @Test
    void thePublicPageNeedsNoSignIn() throws Exception {
        mvc.perform(get("/api/public/track/TRK-MAIN-7K3M9Q2XP")).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", "no-store"));
        verify(service).publicTrack("TRK-MAIN-7K3M9Q2XP");
    }

    @Test
    void signedInTrackingNeedsTheMenu() throws Exception {
        mvc.perform(get("/api/track").param("code", "BKG-MAIN-2026-000001")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/track").param("code", "BKG-MAIN-2026-000001").with(user("CUSTOMER"))).andExpect(status().isOk());
        mvc.perform(get("/api/track").param("code", "BKG-MAIN-2026-000001").with(user("EMPLOYEE"))).andExpect(status().isOk());
        mvc.perform(get("/api/track").param("code", "BKG-MAIN-2026-000001").with(user("DRIVER"))).andExpect(status().isForbidden());
    }

    @Test
    void aCodeIsNeeded() throws Exception {
        mvc.perform(get("/api/track").with(user("EMPLOYEE"))).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    private static RequestPostProcessor user(String role) {
        return jwt().jwt(j -> j.subject(UUID.randomUUID().toString()).claim("username", role.toLowerCase()).claim("name", role)
                .claim("cid", UUID.randomUUID().toString()).claim("role", role));
    }
}
