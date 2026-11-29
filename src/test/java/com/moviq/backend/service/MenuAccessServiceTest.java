/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.moviq.backend.entity.MenuItem;
import com.moviq.backend.entity.Role;
import com.moviq.backend.repository.AppUserRepository;
import com.moviq.backend.repository.MenuAccessRepository;
import com.moviq.backend.repository.MenuItemRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** Checkpoint rules, as in Company Portal: categories, a person's own menus, sub-menus, own ticks, owners. */
class MenuAccessServiceTest {

    private static final UUID COMPANY = UUID.randomUUID();
    private static final UUID OTHER_COMPANY = UUID.randomUUID();
    private static final UUID SPECIAL = UUID.randomUUID();

    private MenuAccessService service;

    @BeforeEach
    void setUp() {
        MenuItemRepository menus = mock(MenuItemRepository.class);
        List<MenuItem> items = new ArrayList<>();
        int order = 0;
        for (Menus.Def d : Menus.CATALOG) {
            MenuItem m = new MenuItem();
            m.setCode(d.code());
            m.setName(d.name());
            m.setCheckpoint(d.checkpoint());
            m.setParentCode(d.parent());
            m.setPath(d.path());
            m.setOwnTick(Menus.OWN_TICK.contains(d.code()));
            m.setSortOrder(order++);
            items.add(m);
        }
        when(menus.findAll()).thenReturn(items);

        List<Object[]> rows = List.of(
                row(COMPANY, "ROLE", "EMPLOYEE", "3000"),
                row(COMPANY, "ROLE", "EMPLOYEE", "1000"),
                row(COMPANY, "ROLE", "CUSTOMER", "*"),
                row(COMPANY, "ROLE", "ADMIN", "*"),
                row(COMPANY, "ROLE", "AGENT", "3000"),
                row(COMPANY, "USER", SPECIAL.toString(), "4003"),
                row(OTHER_COMPANY, "ROLE", "EMPLOYEE", "*"));
        EntityManager em = mock(EntityManager.class);
        Query query = mock(Query.class);
        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(query.getResultList()).thenReturn(rows);

        service = new MenuAccessService(menus, mock(MenuAccessRepository.class), mock(AppUserRepository.class), em,
                mock(TransactionTemplate.class));
        service.reload();
    }

    @Test
    void ownersHaveEveryMenu() {
        assertThat(service.codesOf(COMPANY, UUID.randomUUID(), Role.OWNER)).isNull();
        assertThat(service.can(me(Role.OWNER, UUID.randomUUID()), Menus.CONFIG)).isTrue();
    }

    @Test
    void aMenuGivesItsSubMenus() {
        Set<String> codes = service.codesOf(COMPANY, UUID.randomUUID(), Role.EMPLOYEE);
        assertThat(codes).contains(Menus.HOME, "TRANSFER", Menus.FLEET, Menus.CREW, Menus.STATIONS, Menus.TRANSFER_EDIT)
                .doesNotContain(Menus.WAREHOUSES, Menus.USERS);
    }

    @Test
    void aPersonWithOwnMenusGetsOnlyThose() {
        Set<String> codes = service.codesOf(COMPANY, SPECIAL, Role.EMPLOYEE);
        assertThat(codes).containsExactly(Menus.INVENTORY);
    }

    @Test
    void ownTickIsNotGivenByItsParent() {
        Set<String> codes = service.codesOf(COMPANY, UUID.randomUUID(), Role.AGENT);
        assertThat(codes).contains(Menus.FLEET, Menus.LIVE_MAP).doesNotContain(Menus.TRACKER);
    }

    @Test
    void everyMenuForAdminsButNeverAdministrationForOutsiders() {
        assertThat(service.codesOf(COMPANY, UUID.randomUUID(), Role.ADMIN)).isNull();
        Set<String> customer = service.codesOf(COMPANY, UUID.randomUUID(), Role.CUSTOMER);
        assertThat(customer).contains(Menus.HOME, Menus.PRICING)
                .doesNotContain(Menus.ADMIN_GROUP, Menus.USERS, Menus.MENU_ACCESS, Menus.BRANDS);
    }

    @Test
    void companiesAreKeptApart() {
        assertThat(service.codesOf(OTHER_COMPANY, UUID.randomUUID(), Role.EMPLOYEE)).isNull();
        assertThat(service.codesOf(UUID.randomUUID(), UUID.randomUUID(), Role.EMPLOYEE)).isEmpty();
    }

    @Test
    void theSideMenuShowsAGroupWhenOneOfItsPagesIsAllowed() {
        var tree = service.treeFor(me(Role.EMPLOYEE, SPECIAL));
        assertThat(tree).hasSize(1);
        assertThat(tree.getFirst().code()).isEqualTo("WAREHOUSE");
        assertThat(tree.getFirst().children()).extracting("code").containsExactly(Menus.INVENTORY);
    }

    private static CurrentUser me(Role role, UUID id) {
        return new CurrentUser(id, "u", "U", COMPANY, null, role, null);
    }

    private static Object[] row(UUID company, String type, String key, String checkpoint) {
        return new Object[] {company, type, key, checkpoint};
    }
}
