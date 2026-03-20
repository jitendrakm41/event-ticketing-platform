package com.ticketing.hub.event.dto;

import com.ticketing.hub.event.entity.EventStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventResponse {

    private Long id;
    private String name;
    private String description;
    private String category;
    private LocalDateTime eventDate;
    private EventStatus status;
    private Long venueId;
    private String venueName;
    private String city;
    private Long organizerId;
    private String organizerName;
    private LocalDateTime createdAt;
}
