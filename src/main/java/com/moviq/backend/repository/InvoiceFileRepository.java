/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.InvoiceFile;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface InvoiceFileRepository extends JpaRepository<InvoiceFile, UUID>, JpaSpecificationExecutor<InvoiceFile> {

    /** Without the content (the list of documents). */
    @org.springframework.data.jpa.repository.Query("select new com.moviq.backend.repository.InvoiceFileRepository$FileInfo(f.id, f.invoiceId, f.kind, f.revision, f.fileName, f.contentType, f.sizeBytes, f.createdAt, f.createdBy) from InvoiceFile f where f.invoiceId in :ids order by f.createdAt desc")
    List<FileInfo> infoFor(@org.springframework.data.repository.query.Param("ids") java.util.Collection<UUID> ids);

    record FileInfo(UUID id, UUID invoiceId, String kind, Integer revision, String fileName, String contentType, int sizeBytes,
            java.time.Instant createdAt, String createdBy) {
    }
}
