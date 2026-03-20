package com.ticketing.hub.event.controller;

import com.ticketing.hub.common.dto.ApiResponse;
import com.ticketing.hub.event.dto.EventResponse;
import com.ticketing.hub.event.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/events")
@RequiredArgsConstructor
@Tag(name = "Event", description = "Event management APIs")
public class EventController {

    private final EventService eventService;

    /*@PostMapping
    @Operation(summary = "Create a new event")
    public ResponseEntity<ApiResponse<EventResponse>> create(@Valid @RequestBody EventRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Event created", eventService.createEvent(request)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an event")
    public ResponseEntity<ApiResponse<EventResponse>> update(@PathVariable Long id,
                                                              @Valid @RequestBody EventRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Event updated", eventService.updateEvent(id, request)));
    }

    @PostMapping("/{id}/publish")
    @Operation(summary = "Publish an event")
    public ResponseEntity<ApiResponse<EventResponse>> publish(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Event published", eventService.publishEvent(id)));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel an event")
    public ResponseEntity<ApiResponse<EventResponse>> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Event cancelled", eventService.cancelEvent(id)));
    }*/

    @GetMapping("/{id}")
    @Operation(summary = "Get event by ID")
    public ResponseEntity<ApiResponse<EventResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(eventService.getById(id)));
    }

    @GetMapping
    @Operation(summary = "Get all events")
    public ResponseEntity<ApiResponse<List<EventResponse>>> getAll() {
        return ResponseEntity.ok(ApiResponse.ok(eventService.getAll()));
    }

    @GetMapping("/search")
    @Operation(summary = "Search events by city, category, date range")
    public ResponseEntity<ApiResponse<List<EventResponse>>> search(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toDate) {
        return ResponseEntity.ok(ApiResponse.ok(eventService.searchEvents(city, category, fromDate, toDate)));
    }
}
