/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.AccessDtos.MenuAccessEntry;
import com.moviq.backend.dto.AccessDtos.MenuNode;
import com.moviq.backend.entity.AccessSubject;
import com.moviq.backend.entity.AppUser;
import com.moviq.backend.entity.MenuAccess;
import com.moviq.backend.entity.MenuItem;
import com.moviq.backend.entity.Role;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.repository.AppUserRepository;
import com.moviq.backend.repository.MenuAccessRepository;
import com.moviq.backend.repository.MenuItemRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.Menus;
import com.moviq.backend.security.TenantContext;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Which menus each person may open, from the menu_item and menu_access tables, as in Company Portal. A person with rows of
 * their own gets exactly those; anyone else gets their category's (role's). A menu's checkpoint also gives its sub-menus
 * (except those with their own tick); "*" gives all. Owners always have everything. Customers, agents and drivers never
 * get the Administration menus. Both tables are small and kept in memory per company, so a check costs no database
 * round trip; saving through this service refreshes the copy.
 */
@Service
@RequiredArgsConstructor
public class MenuAccessService {

    private final MenuItemRepository menuRepository;
    private final MenuAccessRepository accessRepository;
    private final AppUserRepository users;
    private final EntityManager entityManager;
    private final TransactionTemplate tx;

    private volatile Snapshot snapshot;

    /** Menus in display order, by checkpoint, children per code, and grants per company and "TYPE:key". */
    private record Snapshot(List<MenuItem> menus, Map<Integer, MenuItem> byCheckpoint, Map<String, List<MenuItem>> children,
                            Map<UUID, Map<String, Set<String>>> grants) {
    }

    /** The menu codes a person may open, or null for every menu. */
    public Set<String> codesOf(CurrentUser me) {
        return codesOf(me.companyId(), me.userId(), me.role());
    }

    public Set<String> codesOf(UUID companyId, UUID userId, Role role) {
        if (role == Role.OWNER) {
            return null;
        }
        Snapshot s = snapshot();
        Map<String, Set<String>> company = s.grants().getOrDefault(companyId, Map.of());
        Set<String> own = company.get(key(AccessSubject.USER, userId.toString()));
        Set<String> given = own != null && !own.isEmpty() ? own : company.getOrDefault(key(AccessSubject.ROLE, role.name()), Set.of());
        boolean external = Role.EXTERNAL.contains(role);
        if (given.contains(MenuAccess.ALL) && !external) {
            return null;
        }
        Set<String> codes = new HashSet<>();
        for (String checkpoint : given) {
            if (MenuAccess.ALL.equals(checkpoint)) {
                s.menus().stream().filter(m -> m.getParentCode() == null).forEach(m -> addWithChildren(s, m, codes));
                continue;
            }
            MenuItem menu = s.byCheckpoint().get(parse(checkpoint));
            if (menu != null) {
                addWithChildren(s, menu, codes);
            }
        }
        if (external) {
            // people outside the company never run it
            removeWithChildren(s, Menus.ADMIN_GROUP, codes);
        }
        return codes;
    }

    /** May this person open any of these menus? */
    public boolean can(CurrentUser me, String... codes) {
        Set<String> mine = codesOf(me);
        return mine == null || Arrays.stream(codes).anyMatch(mine::contains);
    }

    /** The company's active staff working in this brand (or every brand) who may open any of these menus (for notifications). */
    @Transactional(readOnly = true)
    public List<AppUser> staffWith(UUID companyId, UUID brandId, String... codes) {
        return users.findByCompanyIdAndActiveTrue(companyId).stream()
                .filter(u -> u.getRole().isStaff())
                .filter(u -> u.getRole() == Role.OWNER || u.getBrandId() == null || u.getBrandId().equals(brandId))
                .filter(u -> {
                    Set<String> mine = codesOf(companyId, u.getId(), u.getRole());
                    return mine == null || Arrays.stream(codes).anyMatch(mine::contains);
                })
                .toList();
    }

    /** Top-level menus with the sub-menus this person may open (the portal's side menu). */
    public List<MenuNode> treeFor(CurrentUser me) {
        Set<String> codes = codesOf(me);
        return tree(snapshot(), m -> codes == null || codes.contains(m.getCode()));
    }

    /** Every menu, for the Menu access page. */
    public List<MenuNode> menus() {
        return tree(snapshot(), m -> true);
    }

    /** Every category and person in my company that has access rows. */
    @Transactional(readOnly = true)
    public List<MenuAccessEntry> entries() {
        Map<String, MenuAccessEntry> byKey = new TreeMap<>();
        for (MenuAccess a : accessRepository.findAll()) {
            byKey.computeIfAbsent(key(a.getSubjectType(), a.getSubjectKey()),
                    k -> new MenuAccessEntry(a.getSubjectType(), a.getSubjectKey(), label(a.getSubjectType(), a.getSubjectKey()),
                            new ArrayList<>())).checkpoints().add(a.getCheckpoint());
        }
        byKey.values().forEach(e -> e.checkpoints().sort(Comparator.naturalOrder()));
        return List.copyOf(byKey.values());
    }

    /** Replaces one category's or person's checkpoints (a person with none falls back to their category). */
    @Transactional
    public MenuAccessEntry save(CurrentUser me, AccessSubject type, String key, List<String> checkpoints) {
        if (me.role() != Role.OWNER && me.role() != Role.ADMIN) {
            throw ApiException.forbidden("Changing menu access needs the Owner or Admin category");
        }
        String subject = checkSubject(me, type, key);
        TreeSet<String> clean = new TreeSet<>();
        for (String c : checkpoints) {
            String v = c.strip();
            if (!MenuAccess.ALL.equals(v) && !snapshot().byCheckpoint().containsKey(parse(v))) {
                throw ApiException.badRequest("There is no menu with checkpoint " + v);
            }
            clean.add(v);
        }
        if (clean.contains(MenuAccess.ALL)) {
            clean.retainAll(Set.of(MenuAccess.ALL));
        }
        accessRepository.deleteSubject(type, subject);
        accessRepository.flush();
        accessRepository.saveAll(clean.stream().map(c -> MenuAccess.of(type, subject, c)).toList());
        refreshAfterCommit();
        return new MenuAccessEntry(type, subject, label(type, subject), new ArrayList<>(clean));
    }

    /**
     * A new company: each category gets the default menus (only when it has none yet). Runs in its own transaction
     * opened as that company, so the rows are stamped with it.
     */
    public void seedDefaults(UUID companyId) {
        TenantContext.runAs(companyId, () -> tx.executeWithoutResult(status -> {
            if (accessRepository.existsBySubjectType(AccessSubject.ROLE)) {
                return;
            }
            Menus.DEFAULTS.forEach((role, list) -> accessRepository.saveAll(
                    list.stream().map(c -> MenuAccess.of(AccessSubject.ROLE, role, c)).toList()));
        }));
        reload();
    }

    /** Reads both tables again (after start-up sync or a change). Grants of every company, read without the tenant filter. */
    @Transactional(readOnly = true)
    public synchronized void reload() {
        List<MenuItem> menus = new ArrayList<>(menuRepository.findAll());
        menus.sort(Comparator.comparingInt(MenuItem::getSortOrder));
        Map<Integer, MenuItem> byCheckpoint = new HashMap<>();
        Map<String, List<MenuItem>> children = new HashMap<>();
        for (MenuItem m : menus) {
            byCheckpoint.put(m.getCheckpoint(), m);
            if (m.getParentCode() != null) {
                children.computeIfAbsent(m.getParentCode(), k -> new ArrayList<>()).add(m);
            }
        }
        Map<UUID, Map<String, Set<String>>> grants = new HashMap<>();
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(
                "select company_id, subject_type, subject_key, checkpoint from {h-schema}menu_access").getResultList();
        for (Object[] r : rows) {
            grants.computeIfAbsent((UUID) r[0], k -> new HashMap<>())
                    .computeIfAbsent(r[1] + ":" + r[2], k -> new HashSet<>()).add((String) r[3]);
        }
        snapshot = new Snapshot(List.copyOf(menus), Map.copyOf(byCheckpoint), Map.copyOf(children), Map.copyOf(grants));
    }

    // ---- helpers ----

    private Snapshot snapshot() {
        Snapshot s = snapshot;
        if (s == null) {
            reload();
            s = snapshot;
        }
        return s;
    }

    private String checkSubject(CurrentUser me, AccessSubject type, String key) {
        if (type == AccessSubject.ROLE) {
            Role role;
            try {
                role = Role.valueOf(key.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("Unknown user category: " + key);
            }
            if (role == Role.OWNER) {
                throw ApiException.badRequest("Owners always have every menu");
            }
            if (role == Role.ADMIN && me.role() != Role.OWNER) {
                throw ApiException.forbidden("Only an owner can change what admins may open");
            }
            return role.name();
        }
        UUID id;
        try {
            id = UUID.fromString(key.strip());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Unknown user: " + key);
        }
        AppUser u = users.findByIdAndCompanyId(id, me.companyId()).orElseThrow(() -> ApiException.badRequest("Unknown user: " + key));
        if (u.getRole() == Role.OWNER) {
            throw ApiException.badRequest("Owners always have every menu");
        }
        if (!me.allBrands() && !me.brandId().equals(u.getBrandId())) {
            throw ApiException.forbidden("This person belongs to another brand");
        }
        return id.toString();
    }

    /** "Name · username · category" for a person; null otherwise. */
    private String label(AccessSubject type, String key) {
        if (type != AccessSubject.USER) {
            return null;
        }
        try {
            return users.findById(UUID.fromString(key)).map(u -> u.getFullName() + " · " + u.getUsername() + " · " + u.getRole())
                    .orElse("User " + key);
        } catch (IllegalArgumentException e) {
            return key;
        }
    }

    private void refreshAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    reload();
                }
            });
        } else {
            reload();
        }
    }

    private static void addWithChildren(Snapshot s, MenuItem menu, Set<String> codes) {
        if (codes.add(menu.getCode())) {
            for (MenuItem child : s.children().getOrDefault(menu.getCode(), List.of())) {
                // a sub-menu with its own tick comes only when it is given itself
                if (!child.isOwnTick()) {
                    addWithChildren(s, child, codes);
                }
            }
        }
    }

    private static void removeWithChildren(Snapshot s, String code, Set<String> codes) {
        codes.remove(code);
        for (MenuItem child : s.children().getOrDefault(code, List.of())) {
            removeWithChildren(s, child.getCode(), codes);
        }
    }

    /** Top-level menus with their allowed sub-menus; a menu shows when it or one of its sub-menus is allowed. */
    private static List<MenuNode> tree(Snapshot s, Predicate<MenuItem> allowed) {
        List<MenuNode> out = new ArrayList<>();
        for (MenuItem m : s.menus()) {
            if (m.getParentCode() == null) {
                MenuNode node = node(s, m, allowed);
                if (node != null) {
                    out.add(node);
                }
            }
        }
        return out;
    }

    private static MenuNode node(Snapshot s, MenuItem m, Predicate<MenuItem> allowed) {
        List<MenuNode> children = new ArrayList<>();
        for (MenuItem c : s.children().getOrDefault(m.getCode(), List.of())) {
            MenuNode child = node(s, c, allowed);
            if (child != null) {
                children.add(child);
            }
        }
        if (!allowed.test(m) && children.isEmpty()) {
            return null;
        }
        return new MenuNode(m.getCode(), m.getName(), m.getDescription(), m.getCheckpoint(), m.getPath(), m.getIcon(), children,
                m.isOwnTick());
    }

    private static String key(AccessSubject type, String key) {
        return type.name() + ":" + key;
    }

    private static Integer parse(String checkpoint) {
        try {
            return Integer.valueOf(checkpoint.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
