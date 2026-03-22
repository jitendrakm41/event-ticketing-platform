package com.ticketing.hub.seat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ticketing.hub.seat.controller.SeatController;
import com.ticketing.hub.seat.dto.SeatHoldRequest;
import com.ticketing.hub.seat.dto.SeatHoldResponse;
import com.ticketing.hub.seat.dto.SeatResponse;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.entity.SeatType;
import com.ticketing.hub.seat.service.impl.SeatServiceImpl;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class SeatControllerTest {

    private MockMvc mockMvc;
    @Mock private SeatServiceImpl seatService;
    @InjectMocks private SeatController seatController;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(seatController).build();
    }

    @Test
    void getAvailableSeats_shouldReturn200() throws Exception {
        SeatResponse response = SeatResponse.builder()
                .id(1L).eventId(1L).tierId(1L).tierName("VIP")
                .seatRow("1").seatNumber("1").seatType(SeatType.STANDARD)
                .basePrice(new BigDecimal("500.00")).status(SeatStatus.AVAILABLE).build();
        when(seatService.getAvailableSeats(1L)).thenReturn(List.of(response));

        mockMvc.perform(get("/api/v1/events/1/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].status").value("AVAILABLE"));
    }

    @Test
    void holdSeats_shouldReturn200() throws Exception {
        SeatHoldResponse holdResponse = SeatHoldResponse.builder()
                .eventId(1L).heldSeatIds(List.of(1L))
                .holdToken("test-hold-token")
                .holdExpiresAt(LocalDateTime.now().plusMinutes(10))
                .message("Seats held").build();
        when(seatService.holdSeats(eq(1L), any(SeatHoldRequest.class))).thenReturn(holdResponse);

        SeatHoldRequest request = SeatHoldRequest.builder()
                .seatIds(List.of(1L)).userId(1L).build();

        mockMvc.perform(post("/api/v1/events/1/seats/hold")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.heldSeatIds[0]").value(1))
                .andExpect(jsonPath("$.data.holdToken").value("test-hold-token"));
    }
}
