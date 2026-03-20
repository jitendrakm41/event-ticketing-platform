package com.ticketing.hub.event.repository;

import com.ticketing.hub.event.entity.PricingTier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PricingTierRepository extends JpaRepository<PricingTier, Long> {

    List<PricingTier> findByEventId(Long eventId);
}
