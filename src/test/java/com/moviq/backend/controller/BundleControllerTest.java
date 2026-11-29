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
import com.moviq.backend.security.CheckpointInterceptor;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import com.moviq.backend.security.SecurityConfig;
import com.moviq.backend.service.MenuAccessService;
import com.moviq.backend.service.BundleService;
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

/** Bundles API: optional flags may be left out of requests. */
@WebMvcTest(BundleController.class)
@Import({SecurityConfig.class, WebConfig.class, CheckpointInterceptor.class})
@EnableConfigurationProperties(AppProperties.class)
class BundleControllerTest {

    private static final Map<String, Set<String>> MENUS = Map.of(
            "EMPLOYEE", Set.of(Menus.BUNDLES, Menus.BUNDLE_EDIT));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    BundleService service;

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
    void aBundleCanBeCreatedWithoutTheShareFlag() throws Exception {
        mvc.perform(post("/api/bundles").with(user("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transferMode\":\"SEA\",\"packageIds\":[]}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/bundles/" + UUID.randomUUID() + "/packages").with(user("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageIds\":[\"" + UUID.randomUUID() + "\"]}"))
                .andExpect(status().isOk());
    }

    private static RequestPostProcessor user(String role) {
        return jwt().jwt(j -> j.subject(UUID.randomUUID().toString()).claim("username", role.toLowerCase()).claim("name", role)
                .claim("cid", UUID.randomUUID().toString()).claim("role", role));
    }
}
