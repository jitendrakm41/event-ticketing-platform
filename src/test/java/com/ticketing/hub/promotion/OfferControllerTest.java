package com.ticketing.hub.promotion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ticketing.hub.promotion.controller.OfferController;
import com.ticketing.hub.promotion.service.impl.OfferServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class OfferControllerTest {

    private MockMvc mockMvc;
    @Mock private OfferServiceImpl offerService;
    @InjectMocks private OfferController offerController;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(offerController).build();
    }

    /*@Test
    void create_shouldReturn201() throws Exception {
        OfferResponse response = OfferResponse.builder()
                .id(1L).code("SAVE10").discountType(DiscountType.PERCENTAGE).discountValue(new BigDecimal("10.00"))
                .eventId(1L).maxUsage(100).currentUsage(0).build();
        when(offerService.create(any(OfferRequest.class))).thenReturn(response);

        OfferRequest request = OfferRequest.builder()
                .code("SAVE10").discountType(DiscountType.PERCENTAGE).discountValue(new BigDecimal("10.00"))
                .eventId(1L).validFrom(LocalDateTime.now().minusDays(1))
                .validTo(LocalDateTime.now().plusDays(30)).maxUsage(100).build();

        mockMvc.perform(post("/api/v1/offers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value("SAVE10"));
    }*/

    /*@Test
    void validate_shouldReturn200() throws Exception {
        OfferValidationResponse response = OfferValidationResponse.builder()
                .valid(true).code("SAVE10")
                .discountAmount(new BigDecimal("100.00")).finalAmount(new BigDecimal("900.00"))
                .message("Applied").build();
        when(offerService.validate(any(OfferValidationRequest.class))).thenReturn(response);

        OfferValidationRequest request = OfferValidationRequest.builder()
                .code("SAVE10").eventId(1L).originalAmount(new BigDecimal("1000.00")).build();

        mockMvc.perform(post("/api/v1/offers/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.valid").value(true));
    }*/

    @Test
    void getByEvent_shouldReturn200() throws Exception {
        when(offerService.getByEvent(1L)).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/offers/events/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }
}
