package com.ticketing.hub.seat.service;

import com.ticketing.hub.seat.dto.SeatCreateRequest;
import com.ticketing.hub.seat.dto.SeatHoldRequest;
import com.ticketing.hub.seat.dto.SeatHoldResponse;
import com.ticketing.hub.seat.dto.SeatResponse;
import com.ticketing.hub.seat.entity.Seat;

import java.util.List;

public interface SeatService {

    List<SeatResponse> createSeats(Long eventId, List<SeatCreateRequest> requests);

    List<SeatResponse> getAvailableSeats(Long eventId);

    List<SeatResponse> getAllSeats(Long eventId);

    SeatHoldResponse holdSeats(Long eventId, SeatHoldRequest request);

    void bookSeats(List<Long> seatIds);

    void releaseSeats(List<Long> seatIds);

    // internal usage
    List<Seat> markSeatsBooked(List<Long> seatIds);

    List<Seat> markSeatsAvailable(List<Long> seatIds);

    Seat getSeatEntity(Long id);
}
