/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.dto.UserDto;
import com.moviq.backend.dto.UserRequests.CreateUser;
import com.moviq.backend.dto.UserRequests.UpdateUser;
import com.moviq.backend.entity.AppUser;
import com.moviq.backend.entity.Partner;
import com.moviq.backend.entity.Role;
import com.moviq.backend.exception.ApiException;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.repository.AppUserRepository;
import com.moviq.backend.repository.PartnerRepository;
import com.moviq.backend.repository.RefreshTokenRepository;
import com.moviq.backend.security.BrandContext;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.security.TenantContext;
import com.moviq.backend.util.Specs;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sign-ins, as in Company Portal: each person has one category (owner, admin, employee, customer, agent, driver) and
 * optionally a brand. Rules:
 * <ul>
 *   <li>Only an owner makes or changes owners; only owners and admins make admins.</li>
 *   <li>Someone bound to a brand sees and makes people of that brand only.</li>
 *   <li>Customers and agents act for a partner and work in that partner's brand.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final AppUserRepository users;
    private final PartnerRepository partners;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final BrandAccess brands;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<UserDto> list(String q, Boolean active, Role role, Pageable pageable) {
        Specification<AppUser> spec = Specs.<AppUser>eq("companyId", TenantContext.require())
                .and(Specs.textSearch(q, "username", "fullName", "email"))
                .and(Specs.eq("active", active))
                .and(Specs.eq("role", role));
        UUID scope = BrandContext.filterValue();
        if (!BrandContext.ALL.equals(scope)) {
            spec = spec.and(Specs.eq("brandId", scope));
        }
        return PageResponse.of(users.findAll(spec, pageable), UserDto::from);
    }

    @Transactional(readOnly = true)
    public UserDto get(UUID id) {
        return UserDto.from(load(id));
    }

    @Transactional
    public UserDto create(CreateUser req) {
        if (users.existsByUsernameIgnoreCase(req.username())) {
            throw new BusinessRuleException("USERNAME_TAKEN", "Username " + req.username() + " is already in use");
        }
        CurrentUser me = CurrentUser.get();
        AppUser user = new AppUser();
        user.setCompanyId(TenantContext.require());
        user.setUsername(req.username().trim().toLowerCase());
        user.setFullName(req.fullName());
        user.setEmail(req.email());
        user.setPhone(req.phone());
        place(me, user, req.role(), req.brandId(), req.partnerId());
        user.setCrewId(req.crewId());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setMustChangePassword(true);
        AppUser saved = users.save(user);
        audit.record("USER_CREATED", "User", saved.getId(), "role=" + saved.getRole() + ", brand=" + brandCode(saved.getBrandId()));
        return UserDto.from(saved);
    }

    @Transactional
    public UserDto update(UUID id, UpdateUser req) {
        CurrentUser me = CurrentUser.get();
        AppUser user = load(id);
        if (user.getRole() == Role.OWNER && !me.isOwner()) {
            throw ApiException.forbidden("Only an owner can change an owner");
        }
        boolean active = req.active() == null ? user.isActive() : req.active();
        if (user.getId().equals(me.userId())) {
            if (!active) {
                throw new BusinessRuleException("SELF_DISABLE", "You cannot disable your own account");
            }
            if (req.role() != user.getRole() || (user.getRole() != Role.OWNER && !Objects.equals(req.brandId(), user.getBrandId()))) {
                throw new BusinessRuleException("SELF_ROLE", "You cannot change your own category or brand");
            }
        }
        Role oldRole = user.getRole();
        UUID oldBrand = user.getBrandId();
        user.setFullName(req.fullName());
        user.setEmail(req.email());
        user.setPhone(req.phone());
        place(me, user, req.role(), req.brandId(), req.partnerId());
        user.setCrewId(req.crewId());
        user.setActive(active);
        boolean accessChanged = oldRole != user.getRole() || !Objects.equals(oldBrand, user.getBrandId());
        if (accessChanged || !active) {
            // the old tokens carry the old category and brand
            refreshTokens.revokeAllForUser(user.getId());
        }
        audit.record(accessChanged ? "USER_ACCESS_CHANGED" : "USER_UPDATED", "User", id,
                "role=" + user.getRole() + ", brand=" + brandCode(user.getBrandId()) + ", active=" + active);
        return UserDto.from(user);
    }

    /** Sets a temporary password, unlocks the account and ends its sessions. */
    @Transactional
    public void resetPassword(UUID id, String password) {
        AppUser user = load(id);
        if (user.getRole() == Role.OWNER && !CurrentUser.get().isOwner()) {
            throw ApiException.forbidden("Only an owner can reset the password of an owner");
        }
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setMustChangePassword(true);
        user.setLocked(false);
        user.setFailedAttempts(0);
        refreshTokens.revokeAllForUser(id);
        audit.record("USER_PASSWORD_RESET", "User", id, null);
    }

    /** Sets the category, brand and partner, applying who may give what. */
    private void place(CurrentUser me, AppUser user, Role role, UUID brandId, UUID partnerId) {
        if (role == Role.OWNER && !me.isOwner()) {
            throw ApiException.forbidden("Only an owner can make someone an owner");
        }
        if (role == Role.ADMIN && me.role() != Role.OWNER && me.role() != Role.ADMIN) {
            throw ApiException.forbidden("Only owners and admins can make someone an admin");
        }
        UUID brand = role == Role.OWNER ? null : brandId;
        UUID partner = null;
        if (role == Role.CUSTOMER || role == Role.AGENT) {
            if (partnerId == null) {
                throw ApiException.badRequest("Choose the " + (role == Role.CUSTOMER ? "customer" : "agent") + " this person acts for");
            }
            Partner p = partners.findById(partnerId).orElseThrow(() -> ApiException.badRequest("Partner not found"));
            brand = p.getBrandId();
            partner = partnerId;
        }
        if (!me.allBrands()) {
            // a brand-bound admin only makes people of their own brand
            if (brand == null) {
                brand = me.brandId();
            }
            if (!brand.equals(me.brandId())) {
                throw ApiException.forbidden("You can only manage people of your own brand");
            }
        }
        if (Role.EXTERNAL.contains(role) && brand == null) {
            throw ApiException.badRequest("Customers, agents and drivers work in one brand: choose it");
        }
        if (brand != null) {
            brands.check(brand);
            brands.brand(brand);
        }
        user.setRole(role);
        user.setBrandId(brand);
        user.setPartnerId(partner);
    }

    private AppUser load(UUID id) {
        AppUser u = users.findByIdAndCompanyId(id, TenantContext.require())
                .orElseThrow(() -> ResourceNotFoundException.of("User", id));
        UUID scope = BrandContext.filterValue();
        if (!BrandContext.ALL.equals(scope) && !scope.equals(u.getBrandId())) {
            throw ResourceNotFoundException.of("User", id);
        }
        return u;
    }

    private String brandCode(UUID brandId) {
        return brandId == null ? "all" : brands.code(brandId);
    }
}
