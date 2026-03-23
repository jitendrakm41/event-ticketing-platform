package com.ticketing.hub.booking.service;

import com.ticketing.hub.booking.dto.BookingRequest;
import com.ticketing.hub.booking.dto.BookingResponse;

import java.util.List;

public interface BookingService {

    BookingResponse createBooking(BookingRequest request);

    BookingResponse getBooking(Long id);

    BookingResponse cancelBooking(Long id);

    void confirmBooking(Long id);

    void failBooking(Long id);

    List<BookingResponse> getUserBookings(Long userId);

    // internal usage
    com.ticketing.hub.booking.entity.Booking getBookingEntity(Long id);
}
