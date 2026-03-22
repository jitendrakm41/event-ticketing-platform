package com.ticketing.hub.promotion;

import com.ticketing.hub.common.exception.BadRequestException;
import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.entity.EventStatus;
import com.ticketing.hub.event.service.impl.EventServiceImpl;
import com.ticketing.hub.promotion.dto.OfferRequest;
import com.ticketing.hub.promotion.dto.OfferResponse;
import com.ticketing.hub.promotion.dto.OfferValidationRequest;
import com.ticketing.hub.promotion.dto.OfferValidationResponse;
import com.ticketing.hub.promotion.entity.DiscountType;
import com.ticketing.hub.promotion.entity.Offer;
import com.ticketing.hub.promotion.repository.OfferRepository;
import com.ticketing.hub.promotion.service.impl.OfferServiceImpl;
import com.ticketing.hub.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfferServiceTest {

    @Mock
    private OfferRepository offerRepository;

    @Mock
    private EventServiceImpl eventService;

    @InjectMocks
    private OfferServiceImpl offerService;

    private Event event;
    private Offer percentageOffer;

    @BeforeEach
    void setUp() {
        User organizer = User.builder().id(1L).name("Org").build();
        event = Event.builder().id(1L).name("Concert").status(EventStatus.PUBLISHED)
                .organizer(organizer).build();

        percentageOffer = Offer.builder()
                .id(1L).code("SAVE10").description("10% Off")
                .discountType(DiscountType.PERCENTAGE).discountValue(new BigDecimal("10.00"))
                .event(event).validFrom(LocalDateTime.now().minusDays(1))
                .validTo(LocalDateTime.now().plusDays(30))
                .maxUsage(100).currentUsage(0)
                .build();
    }

    @Test
    void create_shouldCreateOffer() {
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(offerRepository.save(any(Offer.class))).thenReturn(percentageOffer);

        OfferRequest request = OfferRequest.builder()
                .code("save10").description("10% Off")
                .discountType(DiscountType.PERCENTAGE).discountValue(new BigDecimal("10.00"))
                .eventId(1L).validFrom(LocalDateTime.now().minusDays(1))
                .validTo(LocalDateTime.now().plusDays(30)).maxUsage(100).build();

        OfferResponse response = offerService.create(request);

        assertThat(response.getCode()).isEqualTo("SAVE10");
        assertThat(response.getDiscountType()).isEqualTo(DiscountType.PERCENTAGE);
        assertThat(response.getDiscountValue()).isEqualByComparingTo(new BigDecimal("10.00"));
    }

    @Test
    void validate_shouldReturnValidForPercentageOffer() {
        when(offerRepository.findByCodeAndEventId("SAVE10", 1L)).thenReturn(Optional.of(percentageOffer));

        OfferValidationRequest request = OfferValidationRequest.builder()
                .code("SAVE10").eventId(1L).originalAmount(new BigDecimal("1000.00")).build();

        OfferValidationResponse response = offerService.validate(request);

        assertThat(response.isValid()).isTrue();
        assertThat(response.getDiscountAmount()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(response.getFinalAmount()).isEqualByComparingTo(new BigDecimal("900.00"));
    }

    @Test
    void validate_shouldReturnValidForFlatOffer() {
        Offer flatOffer = Offer.builder()
                .id(2L).code("FLAT50").description("Flat Off")
                .discountType(DiscountType.FLAT).discountValue(new BigDecimal("50.00"))
                .event(event).validFrom(LocalDateTime.now().minusDays(1))
                .validTo(LocalDateTime.now().plusDays(30))
                .maxUsage(10).currentUsage(0)
                .build();
        when(offerRepository.findByCodeAndEventId("FLAT50", 1L)).thenReturn(Optional.of(flatOffer));

        OfferValidationResponse response = offerService.validate(OfferValidationRequest.builder()
                .code("FLAT50").eventId(1L).originalAmount(new BigDecimal("100.00")).build());

        assertThat(response.isValid()).isTrue();
        assertThat(response.getDiscountAmount()).isEqualByComparingTo(new BigDecimal("50.00"));
        assertThat(response.getFinalAmount()).isEqualByComparingTo(new BigDecimal("50.00"));
    }

    @Test
    void validate_shouldReturnInvalidWhenNotFound() {
        when(offerRepository.findByCodeAndEventId("UNKNOWN", 1L)).thenReturn(Optional.empty());

        OfferValidationResponse response = offerService.validate(OfferValidationRequest.builder()
                .code("UNKNOWN").eventId(1L).originalAmount(new BigDecimal("1000.00")).build());

        assertThat(response.isValid()).isFalse();
        assertThat(response.getMessage()).contains("not found");
    }

    @Test
    void validate_shouldReturnInvalidWhenExpired() {
        percentageOffer.setValidFrom(LocalDateTime.now().minusDays(30));
        percentageOffer.setValidTo(LocalDateTime.now().minusDays(1));
        when(offerRepository.findByCodeAndEventId("SAVE10", 1L)).thenReturn(Optional.of(percentageOffer));

        OfferValidationResponse response = offerService.validate(OfferValidationRequest.builder()
                .code("SAVE10").eventId(1L).originalAmount(new BigDecimal("1000.00")).build());

        assertThat(response.isValid()).isFalse();
        assertThat(response.getMessage()).contains("expired");
    }

    @Test
    void validate_shouldReturnInvalidWhenUsageLimitReached() {
        percentageOffer.setCurrentUsage(100);
        when(offerRepository.findByCodeAndEventId("SAVE10", 1L)).thenReturn(Optional.of(percentageOffer));

        OfferValidationResponse response = offerService.validate(OfferValidationRequest.builder()
                .code("SAVE10").eventId(1L).originalAmount(new BigDecimal("1000.00")).build());

        assertThat(response.isValid()).isFalse();
        assertThat(response.getMessage()).contains("usage limit");
    }

    @Test
    void applyUsage_shouldIncrementUsage() {
        when(offerRepository.findByCodeAndEventId("SAVE10", 1L)).thenReturn(Optional.of(percentageOffer));
        when(offerRepository.save(any(Offer.class))).thenReturn(percentageOffer);

        offerService.applyUsage("SAVE10", 1L);

        assertThat(percentageOffer.getCurrentUsage()).isEqualTo(1);
    }

    @Test
    void applyUsage_shouldThrowWhenNotFound() {
        when(offerRepository.findByCodeAndEventId("UNKNOWN", 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> offerService.applyUsage("UNKNOWN", 1L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void applyUsage_shouldThrowWhenUsageLimitReached() {
        percentageOffer.setCurrentUsage(100);
        when(offerRepository.findByCodeAndEventId("SAVE10", 1L)).thenReturn(Optional.of(percentageOffer));

        assertThatThrownBy(() -> offerService.applyUsage("SAVE10", 1L))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void getByEvent_shouldReturnOffers() {
        when(offerRepository.findByEventId(1L)).thenReturn(List.of(percentageOffer));

        List<OfferResponse> responses = offerService.getByEvent(1L);

        assertThat(responses).hasSize(1);
    }
}
