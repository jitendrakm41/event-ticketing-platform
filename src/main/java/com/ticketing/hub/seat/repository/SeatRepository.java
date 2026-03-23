package com.ticketing.hub.seat.repository;

import com.ticketing.hub.seat.dto.SeatValidationProjection;
import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SeatRepository extends JpaRepository<Seat, Long> {

    List<Seat> findByEventIdAndStatus(Long eventId, SeatStatus status);

    List<Seat> findByEventId(Long eventId);

    List<Seat> findByStatus(SeatStatus status);

    List<Seat> findByIdInAndEventId(List<Long> ids, Long eventId);

    @Query("""
        SELECT s.id as id,
               s.status as status,
               s.event.id as eventId,
               pt.basePrice as price
        FROM Seat s
        JOIN s.pricingTier pt
        WHERE s.id IN :seatIds AND s.event.id = :eventId
        """)
    List<SeatValidationProjection> findSeatsForValidation(
            @Param("seatIds") List<Long> seatIds,
            @Param("eventId") Long eventId
    );
}
