package com.ticketing.hub.seat.controller;

import com.ticketing.hub.common.dto.ApiResponse;
import com.ticketing.hub.seat.dto.SeatHoldRequest;
import com.ticketing.hub.seat.dto.SeatHoldResponse;
import com.ticketing.hub.seat.dto.SeatResponse;
import com.ticketing.hub.seat.service.SeatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/events/{eventId}/seats")
@RequiredArgsConstructor
@Tag(name = "Seat", description = "Seat management APIs")
public class SeatController {

    private final SeatService seatService;

    /*@PostMapping
    @Operation(summary = "Create seats for an event")
    public ResponseEntity<ApiResponse<List<SeatResponse>>> createSeats(
            @PathVariable Long eventId,
            @Valid @RequestBody List<SeatCreateRequest> requests) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Seats created", seatService.createSeats(eventId, requests)));
    }*/

    @GetMapping
    @Operation(summary = "Get available seats for an event")
    public ResponseEntity<ApiResponse<List<SeatResponse>>> getAvailableSeats(@PathVariable Long eventId) {
        return ResponseEntity.ok(ApiResponse.ok(seatService.getAvailableSeats(eventId)));
    }

    @GetMapping("/all")
    @Operation(summary = "Get all seats for an event")
    public ResponseEntity<ApiResponse<List<SeatResponse>>> getAllSeats(@PathVariable Long eventId) {
        return ResponseEntity.ok(ApiResponse.ok(seatService.getAllSeats(eventId)));
    }

    @PostMapping("/hold")
    @Operation(summary = "Hold seats for booking")
    public ResponseEntity<ApiResponse<SeatHoldResponse>> holdSeats(
            @PathVariable Long eventId,
            @Valid @RequestBody SeatHoldRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Seats held", seatService.holdSeats(eventId, request)));
    }
}
