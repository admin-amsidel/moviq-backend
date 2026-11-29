/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.exception.ResourceNotFoundException;
import com.moviq.backend.security.TenantContext;
import com.moviq.backend.dto.PageResponse;
import com.moviq.backend.entity.Notification;
import com.moviq.backend.repository.NotificationRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.entity.AppUser;
import com.moviq.backend.repository.AppUserRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notifications;
    private final AppUserRepository users;
    private final EmailService email;
    private final MenuAccessService menuAccess;

    public record NotificationDto(UUID id, String title, String message, String link, String type, boolean read,
            Instant createdAt) {

        static NotificationDto from(Notification n) {
            return new NotificationDto(n.getId(), n.getTitle(), n.getMessage(), n.getLink(), n.getType(), n.isRead(),
                    n.getCreatedAt());
        }
    }

    /** In-app message to the staff of the brand who may open this menu (and to owners and all-brands staff). */
    @Transactional
    public void notifyStaff(UUID brandId, String menu, String title, String message, String link, String type) {
        notifyUsers(menuAccess.staffWith(TenantContext.require(), brandId, menu).stream().map(AppUser::getId).toList(),
                title, message, link, type);
    }

    /** In-app message to the partner's portal users, plus an e-mail to the partner's address after commit. */
    @Transactional
    public void notifyPartnerUsers(UUID partnerId, String title, String message, String link, String type,
            String emailTo, String emailHtml) {
        notifyUsers(users.findByCompanyIdAndPartnerIdAndActiveTrue(TenantContext.require(), partnerId).stream()
                .map(AppUser::getId).toList(), title, message, link, type);
        if (emailTo != null && emailHtml != null) {
            afterCommit(() -> email.send(emailTo, title, emailHtml));
        }
    }

    @Transactional
    public void notifyUsers(Collection<UUID> userIds, String title, String message, String link, String type) {
        for (UUID userId : userIds) {
            Notification n = new Notification();
            n.setUserId(userId);
            n.setTitle(title);
            n.setMessage(message);
            n.setLink(link);
            n.setType(type);
            notifications.save(n);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> mine(boolean unreadOnly, Pageable pageable) {
        UUID me = CurrentUser.get().userId();
        var page = unreadOnly ? notifications.findByUserIdAndReadFalseOrderByCreatedAtDesc(me, pageable)
                : notifications.findByUserIdOrderByCreatedAtDesc(me, pageable);
        return PageResponse.of(page, NotificationDto::from);
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return notifications.countByUserIdAndReadFalse(CurrentUser.get().userId());
    }

    @Transactional
    public void markRead(UUID id) {
        Notification n = notifications.findById(id)
                .filter(x -> x.getUserId().equals(CurrentUser.get().userId()))
                .orElseThrow(() -> ResourceNotFoundException.of("Notification", id));
        n.setRead(true);
        n.setReadAt(Instant.now());
    }

    @Transactional
    public int markAllRead() {
        return notifications.markAllRead(CurrentUser.get().userId(), Instant.now());
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
