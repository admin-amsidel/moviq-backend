/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * One change to one record, written by the database's audit trigger (V9__audit_trail.sql), never by the app: the app
 * only reads it. old_data / new_data are JSON objects of the record's fields (for a change, only those that changed).
 */
@Getter
@Entity
@Immutable
@Table(name = "audit_trail")
public class AuditTrail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id")
    private UUID companyId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "table_name", nullable = false, length = 60)
    private String tableName;

    @Column(name = "record_id", length = 80)
    private String recordId;

    @Column(nullable = false, length = 6)
    private String operation;

    @Column(nullable = false, length = 120)
    private String username;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "client_ip", length = 60)
    private String clientIp;

    @Column(length = 300)
    private String request;

    @Column(name = "tx_id", nullable = false)
    private Long txId;

    @Column(name = "changed_columns", length = 2000)
    private String changedColumns;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "old_data", columnDefinition = "jsonb")
    private String oldData;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "new_data", columnDefinition = "jsonb")
    private String newData;
}
