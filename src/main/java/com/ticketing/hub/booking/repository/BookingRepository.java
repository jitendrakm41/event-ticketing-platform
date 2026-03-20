package com.ticketing.hub.booking.repository;

import com.ticketing.hub.booking.entity.Booking;
import com.ticketing.hub.booking.entity.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByUserId(Long userId);

    List<Booking> findByEventId(Long eventId);

    /**
     * Find seat IDs that already have an active booking (PENDING or CONFIRMED).
     * Used as a DB-level safety net to prevent double-booking.
     */
    @Query("SELECT bi.seat.id FROM BookingItem bi WHERE bi.seat.id IN :seatIds AND bi.booking.status IN :statuses")
    List<Long> findActiveBookingSeatIds(@Param("seatIds") List<Long> seatIds, @Param("statuses") List<BookingStatus> statuses);
}
