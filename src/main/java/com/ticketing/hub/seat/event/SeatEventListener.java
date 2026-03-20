package com.ticketing.hub.seat.event;

import com.ticketing.hub.booking.event.BookingConfirmedEvent;
import com.ticketing.hub.booking.event.BookingCancelledEvent;
import com.ticketing.hub.booking.event.BookingFailedEvent;
import com.ticketing.hub.seat.service.SeatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;

@Component
@RequiredArgsConstructor
@Slf4j
public class SeatEventListener {

    private static final String TAG = "[SEAT][EVENT][BOOKING]";
    private final SeatService seatService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleBookingConfirmed(BookingConfirmedEvent event) {
        log.info("{}[CONFIRMED] Received → bookingId={}, seats={}",
                TAG,
                event.getBookingId(),
                event.getSeatIds()
        );

        seatService.bookSeats(event.getSeatIds());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleBookingFailed(BookingFailedEvent event) {
        log.info("{}[FAILED] Received → bookingId={}, seats={}",
                TAG,
                event.getBookingId(),
                event.getSeatIds()
        );
        seatService.releaseSeats(event.getSeatIds());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleBookingCancelled(BookingCancelledEvent event) {
        log.info("{}[CANCELLED] Received → bookingId={}, seats={}",
                TAG,
                event.getBookingId(),
                event.getSeatIds()
        );
        seatService.releaseSeats(event.getSeatIds());
    }
}
