/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.moviq.backend.config.AppProperties;
import com.moviq.backend.config.WebConfig;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.security.CheckpointInterceptor;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import com.moviq.backend.security.SecurityConfig;
import com.moviq.backend.service.MenuAccessService;
import com.moviq.backend.service.PackageService;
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

/** Packaging API: its checkpoints, the request rules and what an unpriceable package returns. */
@WebMvcTest(PackageController.class)
@Import({SecurityConfig.class, WebConfig.class, CheckpointInterceptor.class})
@EnableConfigurationProperties(AppProperties.class)
class PackageControllerTest {

    private static final Map<String, Set<String>> MENUS = Map.of(
            "EMPLOYEE", Set.of(Menus.PACKAGES, Menus.PACKAGE_EDIT, Menus.PACKAGE_SCAN),
            "AGENT", Set.of(Menus.PACKAGE_SCAN),
            "CUSTOMER", Set.of(Menus.HOME));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    PackageService service;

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
    void employeeWithPackagesCanList() throws Exception {
        when(service.list(any(), any(), any(), any(), any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        mvc.perform(get("/api/packages").with(user("EMPLOYEE"))).andExpect(status().isOk());
    }

    @Test
    void scanningNeedsOnlyTheScanCheckpoint() throws Exception {
        mvc.perform(get("/api/packages/by-code").param("code", "PKG-MAIN-2026-000001").with(user("AGENT"))).andExpect(status().isOk());
        mvc.perform(get("/api/packages").with(user("AGENT"))).andExpect(status().isForbidden());
    }

    @Test
    void withoutThePackagingMenusEverythingIsRefused() throws Exception {
        mvc.perform(get("/api/packages").with(user("CUSTOMER"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/packages").with(user("AGENT")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void aPackageNeedsCustomerConsignorConsigneeModesAndAPricingMethod() throws Exception {
        mvc.perform(post("/api/packages").with(user("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON).content("{\"transferModes\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.customerId").exists())
                .andExpect(jsonPath("$.details.consignorName").exists())
                .andExpect(jsonPath("$.details.consigneeName").exists())
                .andExpect(jsonPath("$.details.consigneeAddress").exists())
                .andExpect(jsonPath("$.details.transferModes").exists())
                .andExpect(jsonPath("$.details.chargeMethod").exists());
    }

    @Test
    void noFittingRateCardSaysSo() throws Exception {
        when(service.quote(any())).thenThrow(new BusinessRuleException("NO_PRICE", "No rate card fits air on 2026-11-20."));
        mvc.perform(post("/api/packages/quote").with(user("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transferMode\":\"AIR\",\"weightKg\":10}"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.error").value("No rate card fits air on 2026-11-20."));
    }

    private static RequestPostProcessor user(String role) {
        return jwt().jwt(j -> j.subject(UUID.randomUUID().toString()).claim("username", role.toLowerCase()).claim("name", role)
                .claim("cid", UUID.randomUUID().toString()).claim("role", role));
    }
}
