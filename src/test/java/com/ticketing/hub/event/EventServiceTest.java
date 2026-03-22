package com.ticketing.hub.event;

import com.ticketing.hub.common.exception.BadRequestException;
import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.event.dto.EventRequest;
import com.ticketing.hub.event.dto.EventResponse;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.entity.EventStatus;
import com.ticketing.hub.event.entity.Venue;
import com.ticketing.hub.event.repository.EventRepository;
import com.ticketing.hub.event.repository.VenueRepository;
import com.ticketing.hub.event.service.impl.EventServiceImpl;
import com.ticketing.hub.user.entity.User;
import com.ticketing.hub.user.entity.UserRole;
import com.ticketing.hub.user.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;

    @Mock
    private VenueRepository venueRepository;

    @Mock
    private UserServiceImpl userService;

    @InjectMocks
    private EventServiceImpl eventService;

    private User organizer;
    private Venue venue;
    private Event event;
    private EventRequest eventRequest;

    @BeforeEach
    void setUp() {
        organizer = User.builder().id(1L).name("Organizer").email("org@test.com")
                .passwordHash("pass").role(UserRole.ORGANIZER).build();

        venue = Venue.builder().id(1L).name("Stadium").city("Mumbai")
                .address("Main St").capacity(50000).build();

        event = Event.builder()
                .id(1L).name("Concert").description("Live concert")
                .category("Music")
                .eventDate(LocalDateTime.now().plusDays(30))
                .status(EventStatus.DRAFT).venue(venue).organizer(organizer)
                .createdAt(LocalDateTime.now()).build();

        eventRequest = EventRequest.builder()
                .name("Concert").description("Live concert")
                .category("Music")
                .eventDate(LocalDateTime.now().plusDays(30))
                .venueId(1L).organizerId(1L).build();
    }

    @Test
    void createEvent_shouldCreateEvent() {
        when(userService.getUserEntity(1L)).thenReturn(organizer);
        when(venueRepository.findById(1L)).thenReturn(Optional.of(venue));
        when(eventRepository.save(any(Event.class))).thenReturn(event);

        EventResponse response = eventService.createEvent(eventRequest);

        assertThat(response.getName()).isEqualTo("Concert");
        assertThat(response.getStatus()).isEqualTo(EventStatus.DRAFT);
        verify(eventRepository).save(any(Event.class));
    }

    @Test
    void updateEvent_shouldUpdateEvent() {
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        when(venueRepository.findById(1L)).thenReturn(Optional.of(venue));
        when(eventRepository.save(any(Event.class))).thenReturn(event);

        EventResponse response = eventService.updateEvent(1L, eventRequest);

        assertThat(response).isNotNull();
        verify(eventRepository).save(any(Event.class));
    }

    @Test
    void updateEvent_shouldThrowForCancelledEvent() {
        event.setStatus(EventStatus.CANCELLED);
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.updateEvent(1L, eventRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Cannot update a cancelled event");
    }

    @Test
    void publishEvent_shouldPublishDraftEvent() {
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        Event published = Event.builder().id(1L).name("Concert").status(EventStatus.PUBLISHED)
                .venue(venue).organizer(organizer).createdAt(LocalDateTime.now()).build();
        when(eventRepository.save(any(Event.class))).thenReturn(published);

        EventResponse response = eventService.publishEvent(1L);

        assertThat(response.getStatus()).isEqualTo(EventStatus.PUBLISHED);
    }

    @Test
    void publishEvent_shouldThrowForNonDraftEvent() {
        event.setStatus(EventStatus.PUBLISHED);
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.publishEvent(1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Only DRAFT events can be published");
    }

    @Test
    void cancelEvent_shouldCancelEvent() {
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        Event cancelled = Event.builder().id(1L).name("Concert").status(EventStatus.CANCELLED)
                .venue(venue).organizer(organizer).createdAt(LocalDateTime.now()).build();
        when(eventRepository.save(any(Event.class))).thenReturn(cancelled);

        EventResponse response = eventService.cancelEvent(1L);

        assertThat(response.getStatus()).isEqualTo(EventStatus.CANCELLED);
    }

    @Test
    void cancelEvent_shouldThrowForAlreadyCancelled() {
        event.setStatus(EventStatus.CANCELLED);
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.cancelEvent(1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already cancelled");
    }

    @Test
    void getById_shouldReturnEvent() {
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));

        EventResponse response = eventService.getById(1L);

        assertThat(response.getId()).isEqualTo(1L);
    }

    @Test
    void getById_shouldThrowWhenNotFound() {
        when(eventRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> eventService.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void searchEvents_shouldReturnResults() {
        when(eventRepository.searchEvents(any(), any(), any(), any()))
                .thenReturn(List.of(event));

        List<EventResponse> results = eventService.searchEvents("Mumbai", null, null, null);

        assertThat(results).hasSize(1);
    }

    @Test
    void getAll_shouldReturnAllEvents() {
        when(eventRepository.findAll()).thenReturn(List.of(event));

        List<EventResponse> results = eventService.getAll();

        assertThat(results).hasSize(1);
    }
}
