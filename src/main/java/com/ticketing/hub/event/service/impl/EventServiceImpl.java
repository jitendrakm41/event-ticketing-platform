package com.ticketing.hub.event.service.impl;

import com.ticketing.hub.common.exception.BadRequestException;
import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.event.dto.EventRequest;
import com.ticketing.hub.event.dto.EventResponse;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.entity.EventStatus;
import com.ticketing.hub.event.entity.Venue;
import com.ticketing.hub.event.repository.EventRepository;
import com.ticketing.hub.event.repository.VenueRepository;
import com.ticketing.hub.event.service.EventService;
import com.ticketing.hub.user.entity.User;
import com.ticketing.hub.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EventServiceImpl implements EventService {

    private final EventRepository eventRepository;
    private final UserService userService;
    private final VenueRepository venueRepository;

    @Override
    @Transactional
    public EventResponse createEvent(EventRequest request) {
        User organizer = userService.getUserEntity(request.getOrganizerId());
        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue", request.getVenueId()));
        Event event = Event.builder()
                .name(request.getName())
                .description(request.getDescription())
                .category(request.getCategory())
                .eventDate(request.getEventDate())
                .status(EventStatus.DRAFT)
                .venue(venue)
                .organizer(organizer)
                .build();
        return toResponse(eventRepository.save(event));
    }

    @Override
    @Transactional
    public EventResponse updateEvent(Long id, EventRequest request) {
        Event event = getEventEntity(id);
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new BadRequestException("Cannot update a cancelled event");
        }
        event.setName(request.getName());
        event.setDescription(request.getDescription());
        event.setCategory(request.getCategory());
        event.setEventDate(request.getEventDate());
        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue", request.getVenueId()));
        event.setVenue(venue);
        return toResponse(eventRepository.save(event));
    }

    @Override
    @Transactional
    public EventResponse publishEvent(Long id) {
        Event event = getEventEntity(id);
        if (event.getStatus() != EventStatus.DRAFT) {
            throw new BadRequestException("Only DRAFT events can be published");
        }
        event.setStatus(EventStatus.PUBLISHED);
        return toResponse(eventRepository.save(event));
    }

    @Override
    @Transactional
    public EventResponse cancelEvent(Long id) {
        Event event = getEventEntity(id);
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new BadRequestException("Event is already cancelled");
        }
        event.setStatus(EventStatus.CANCELLED);
        return toResponse(eventRepository.save(event));
    }

    @Override
    @Transactional(readOnly = true)
    public EventResponse getById(Long id) {
        return toResponse(getEventEntity(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventResponse> searchEvents(String city, String category,
                                            LocalDateTime fromDate, LocalDateTime toDate) {
        return eventRepository.searchEvents(city, category, fromDate, toDate).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventResponse> getAll() {
        return eventRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public Event getEventEntity(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Event", id));
    }

    private EventResponse toResponse(Event event) {
        return EventResponse.builder()
                .id(event.getId())
                .name(event.getName())
                .description(event.getDescription())
                .category(event.getCategory())
                .eventDate(event.getEventDate())
                .status(event.getStatus())
                .venueId(event.getVenue().getId())
                .venueName(event.getVenue().getName())
                .city(event.getVenue().getCity())
                .organizerId(event.getOrganizer().getId())
                .organizerName(event.getOrganizer().getName())
                .createdAt(event.getCreatedAt())
                .build();
    }
}
