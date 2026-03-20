package com.ticketing.hub.seat.repository;

import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SeatRepository extends JpaRepository<Seat, Long> {

    List<Seat> findByEventIdAndStatus(Long eventId, SeatStatus status);

    List<Seat> findByEventId(Long eventId);

    List<Seat> findByStatus(SeatStatus status);

    List<Seat> findByIdInAndEventId(List<Long> ids, Long eventId);
}
