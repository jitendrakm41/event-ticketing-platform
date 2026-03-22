package com.ticketing.hub.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ticketing.hub.event.controller.EventController;
import com.ticketing.hub.event.dto.EventResponse;
import com.ticketing.hub.event.entity.EventStatus;
import com.ticketing.hub.event.service.impl.EventServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class EventControllerTest {

    private MockMvc mockMvc;
    @Mock private EventServiceImpl eventService;
    @InjectMocks private EventController eventController;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(eventController).build();
    }

    private EventResponse sampleResponse() {
        return EventResponse.builder()
                .id(1L).name("Concert").city("Mumbai").category("Music")
                .venueId(1L).venueName("Stadium").eventDate(LocalDateTime.now().plusDays(30))
                .status(EventStatus.DRAFT).organizerId(1L).organizerName("Org")
                .createdAt(LocalDateTime.now()).build();
    }

    /*@Test
    void create_shouldReturn201() throws Exception {
        when(eventService.createEvent(any(EventRequest.class))).thenReturn(sampleResponse());

        EventRequest request = EventRequest.builder()
                .name("Concert").category("Music")
                .venueId(1L).eventDate(LocalDateTime.now().plusDays(30))
                .organizerId(1L).build();

        mockMvc.perform(post("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Concert"));
    }*/

    @Test
    void getById_shouldReturn200() throws Exception {
        when(eventService.getById(1L)).thenReturn(sampleResponse());
        mockMvc.perform(get("/api/v1/events/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1));
    }

    /*@Test
    void publish_shouldReturn200() throws Exception {
        EventResponse published = sampleResponse();
        published.setStatus(EventStatus.PUBLISHED);
        when(eventService.publishEvent(1L)).thenReturn(published);

        mockMvc.perform(post("/api/v1/events/1/publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
    }*/

    @Test
    void getAll_shouldReturn200() throws Exception {
        when(eventService.getAll()).thenReturn(List.of(sampleResponse()));
        mockMvc.perform(get("/api/v1/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void search_shouldReturn200() throws Exception {
        when(eventService.searchEvents(any(), any(), any(), any()))
                .thenReturn(List.of(sampleResponse()));
        mockMvc.perform(get("/api/v1/events/search").param("city", "Mumbai"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }
}
