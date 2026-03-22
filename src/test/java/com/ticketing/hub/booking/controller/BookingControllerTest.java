package com.ticketing.hub.booking.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ticketing.hub.booking.dto.BookingRequest;
import com.ticketing.hub.booking.dto.BookingResponse;
import com.ticketing.hub.booking.entity.BookingStatus;
import com.ticketing.hub.booking.service.impl.BookingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class BookingControllerTest {

    private MockMvc mockMvc;
    @Mock private BookingServiceImpl bookingService;
    @InjectMocks private BookingController bookingController;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(bookingController).build();
    }

    private BookingResponse sampleResponse() {
        return BookingResponse.builder()
                .id(1L).userId(1L).userName("John").eventId(1L).eventName("Concert")
                .status(BookingStatus.PENDING).totalAmount(new BigDecimal("500.00"))
                .discountAmount(BigDecimal.ZERO).finalAmount(new BigDecimal("500.00")).items(List.of())
                .bookingTime(LocalDateTime.now()).build();
    }

    @Test
    void create_shouldReturn201() throws Exception {
        when(bookingService.createBooking(any(BookingRequest.class))).thenReturn(sampleResponse());

        BookingRequest request = BookingRequest.builder()
                .userId(1L).eventId(1L).seatIds(List.of(1L)).holdToken("test-token").build();

        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void getById_shouldReturn200() throws Exception {
        when(bookingService.getBooking(1L)).thenReturn(sampleResponse());
        mockMvc.perform(get("/api/v1/bookings/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1));
    }

    @Test
    void cancel_shouldReturn200() throws Exception {
        BookingResponse cancelled = sampleResponse();
        cancelled.setStatus(BookingStatus.CANCELLED);
        when(bookingService.cancelBooking(1L)).thenReturn(cancelled);

        mockMvc.perform(post("/api/v1/bookings/1/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    void getUserBookings_shouldReturn200() throws Exception {
        when(bookingService.getUserBookings(1L)).thenReturn(List.of(sampleResponse()));
        mockMvc.perform(get("/api/v1/bookings/users/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }
}
