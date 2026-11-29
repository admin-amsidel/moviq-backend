/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.PaymentReceipt;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PaymentReceiptRepository extends JpaRepository<PaymentReceipt, UUID>, JpaSpecificationExecutor<PaymentReceipt> {

    @org.springframework.data.jpa.repository.Query("select new com.moviq.backend.repository.PaymentReceiptRepository$ReceiptInfo(r.id, r.paymentId, r.fileName, r.contentType, r.sizeBytes, r.createdAt, r.createdBy) from PaymentReceipt r where r.paymentId in :ids order by r.createdAt")
    List<ReceiptInfo> infoFor(@org.springframework.data.repository.query.Param("ids") java.util.Collection<UUID> ids);

    record ReceiptInfo(UUID id, UUID paymentId, String fileName, String contentType, int sizeBytes, java.time.Instant createdAt, String createdBy) {
    }
}
