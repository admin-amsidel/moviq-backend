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
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.security.CheckpointInterceptor;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import com.moviq.backend.security.SecurityConfig;
import com.moviq.backend.service.CrewService;
import com.moviq.backend.service.FleetService;
import com.moviq.backend.service.MenuAccessService;
import com.moviq.backend.service.StationService;
import com.moviq.backend.service.TrackingService;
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

/** The checkpoint (menu access) check in front of the Transfer APIs, the brand header, and the API's error format. */
@WebMvcTest(TransferController.class)
@Import({SecurityConfig.class, WebConfig.class, CheckpointInterceptor.class})
@EnableConfigurationProperties(AppProperties.class)
class TransferControllerTest {

    /** What each test person may open (the real rules are tested in MenuAccessServiceTest). */
    private static final Map<String, Set<String>> MENUS = Map.of(
            "EMPLOYEE", Set.of(Menus.FLEET, Menus.CREW),
            "CUSTOMER", Set.of(Menus.HOME),
            "DRIVER", Set.of(Menus.SHIPMENT_UPDATE));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    FleetService fleet;

    @MockitoBean
    CrewService crew;

    @MockitoBean
    StationService stations;

    @MockitoBean
    TrackingService tracking;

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
    void anonymousCallsAreRejected() throws Exception {
        mvc.perform(get("/api/fleet")).andExpect(status().isUnauthorized());
    }

    @Test
    void employeeWithTheFleetMenuCanList() throws Exception {
        when(fleet.list(any(), any(), any(), any(), any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        mvc.perform(get("/api/fleet").with(user("EMPLOYEE"))).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void ownerAlwaysHasEveryMenu() throws Exception {
        when(fleet.list(any(), any(), any(), any(), any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        mvc.perform(get("/api/fleet").with(user("OWNER"))).andExpect(status().isOk());
    }

    @Test
    void withoutTheCheckpointTheApiIsRefused() throws Exception {
        mvc.perform(post("/api/fleet").with(user("EMPLOYEE")).contentType(MediaType.APPLICATION_JSON).content("{\"unitKind\":\"TRUCK\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("You do not have access to this menu. Ask your admin."));
        mvc.perform(get("/api/crew").with(user("CUSTOMER"))).andExpect(status().isForbidden());
        verifyNoInteractions(fleet, crew);
    }

    @Test
    void driversAtAStationGetTheFleetAndCrewLists() throws Exception {
        mvc.perform(get("/api/fleet/options").with(user("DRIVER"))).andExpect(status().isOk());
        mvc.perform(get("/api/crew/options").with(user("DRIVER"))).andExpect(status().isOk());
        mvc.perform(get("/api/fleet").with(user("DRIVER"))).andExpect(status().isForbidden());
    }

    @Test
    void aBadBrandHeaderIsRefused() throws Exception {
        mvc.perform(get("/api/fleet").with(user("OWNER")).header("X-Brand-Id", "not-a-brand"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Unknown brand"));
    }

    @Test
    void invalidBodyReturnsFieldErrors() throws Exception {
        mvc.perform(post("/api/fleet").with(user("OWNER")).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.details.unitKind").exists());
    }

    @Test
    void unknownUnitIs404() throws Exception {
        UUID id = UUID.randomUUID();
        when(fleet.get(id)).thenThrow(ResourceNotFoundException.of("Fleet unit", id));
        mvc.perform(get("/api/fleet/" + id).with(user("EMPLOYEE"))).andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void trackersPostWithoutSigningIn() throws Exception {
        when(tracking.ingest(any(), any(), any())).thenReturn(new com.moviq.backend.dto.TransferDtos.IngestResult(1, 0));
        mvc.perform(post("/api/tracking/ingest").header("X-Tracking-Id", "GPS-1").header("X-Tracker-Token", "t")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"points\":[{\"latitude\":19.1,\"longitude\":72.9,\"recordedAt\":\"2026-11-12T10:00:00Z\"}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accepted").value(1));
    }

    /** A signed-in person of the given category, with the claims the portal's tokens carry. */
    private static RequestPostProcessor user(String role) {
        return jwt().jwt(j -> j.subject(UUID.randomUUID().toString()).claim("username", role.toLowerCase()).claim("name", role)
                .claim("cid", UUID.randomUUID().toString()).claim("role", role));
    }
}
