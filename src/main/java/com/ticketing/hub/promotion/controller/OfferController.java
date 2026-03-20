package com.ticketing.hub.promotion.controller;

import com.ticketing.hub.common.dto.ApiResponse;
import com.ticketing.hub.promotion.dto.OfferResponse;
import com.ticketing.promotion.dto.*;
import com.ticketing.hub.promotion.service.OfferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/offers")
@RequiredArgsConstructor
@Tag(name = "Offer", description = "Offer management APIs")
public class OfferController {

    private final OfferService offerService;

    /*@PostMapping
    @Operation(summary = "Create an offer")
    public ResponseEntity<ApiResponse<OfferResponse>> create(@Valid @RequestBody OfferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Offer created", offerService.create(request)));
    }

    @PostMapping("/validate")
    @Operation(summary = "Validate an offer code")
    public ResponseEntity<ApiResponse<OfferValidationResponse>> validate(
            @Valid @RequestBody OfferValidationRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(offerService.validate(request)));
    }*/

    @GetMapping("/events/{eventId}")
    @Operation(summary = "Get offers for an event")
    public ResponseEntity<ApiResponse<List<OfferResponse>>> getByEvent(@PathVariable Long eventId) {
        return ResponseEntity.ok(ApiResponse.ok(offerService.getByEvent(eventId)));
    }
}
