/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.InvoiceHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface InvoiceHistoryRepository extends JpaRepository<InvoiceHistory, UUID>, JpaSpecificationExecutor<InvoiceHistory> {

    List<InvoiceHistory> findByInvoiceIdOrderByOccurredAtDesc(UUID invoiceId);
}
