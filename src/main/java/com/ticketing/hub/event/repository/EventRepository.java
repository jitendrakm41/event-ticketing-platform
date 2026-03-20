package com.ticketing.hub.event.repository;

import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.entity.EventStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findByVenueCity(String city);

    List<Event> findByCategory(String category);

    List<Event> findByStatus(EventStatus status);

    @Query("SELECT e FROM Event e WHERE " +
            "(:city IS NULL OR e.venue.city = :city) AND " +
            "(:category IS NULL OR e.category = :category) AND " +
            "(:fromDate IS NULL OR e.eventDate >= :fromDate) AND " +
            "(:toDate IS NULL OR e.eventDate <= :toDate) AND " +
            "e.status = 'PUBLISHED'")
    List<Event> searchEvents(@Param("city") String city,
                             @Param("category") String category,
                             @Param("fromDate") LocalDateTime fromDate,
                             @Param("toDate") LocalDateTime toDate);
}
