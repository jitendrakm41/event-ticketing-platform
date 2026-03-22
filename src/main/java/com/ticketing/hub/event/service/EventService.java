package com.ticketing.hub.event.service;

import com.ticketing.hub.event.dto.EventRequest;
import com.ticketing.hub.event.dto.EventResponse;
import com.ticketing.hub.event.entity.Event;

import java.time.LocalDateTime;
import java.util.List;

public interface EventService {

    EventResponse createEvent(EventRequest request);

    EventResponse updateEvent(Long id, EventRequest request);

    EventResponse publishEvent(Long id);

    EventResponse cancelEvent(Long id);

    EventResponse getById(Long id);

    List<EventResponse> searchEvents(String city, String category,
                                     LocalDateTime fromDate, LocalDateTime toDate);

    List<EventResponse> getAll();

    // Internal use (used by BookingService)
    Event getEventEntity(Long id);
}
