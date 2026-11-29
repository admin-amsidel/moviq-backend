/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.repository;

import com.moviq.backend.entity.BookingLine;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingLineRepository extends JpaRepository<BookingLine, UUID> {

    List<BookingLine> findByBookingIdOrderByLineNoAsc(UUID bookingId);

    @Modifying(flushAutomatically = true)
    @Query("delete from BookingLine l where l.bookingId = :bookingId")
    void deleteByBooking(@Param("bookingId") UUID bookingId);
}
