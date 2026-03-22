package com.ticketing.hub.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketing.hub.user.controller.UserController;
import com.ticketing.hub.user.dto.UserRequest;
import com.ticketing.hub.user.dto.UserResponse;
import com.ticketing.hub.user.entity.UserRole;
import com.ticketing.hub.user.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    private MockMvc mockMvc;
    @Mock private UserServiceImpl userService;
    @InjectMocks private UserController userController;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(userController).build();
    }

    @Test
    void register_shouldReturn201() throws Exception {
        UserResponse response = UserResponse.builder()
                .id(1L).name("John").email("john@example.com")
                .role(UserRole.CUSTOMER).createdAt(LocalDateTime.now()).build();
        when(userService.register(any(UserRequest.class))).thenReturn(response);

        UserRequest request = UserRequest.builder()
                .name("John").email("john@example.com")
                .password("pass123").role(UserRole.CUSTOMER).build();

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void getById_shouldReturn200() throws Exception {
        UserResponse response = UserResponse.builder()
                .id(1L).name("John").email("john@example.com").role(UserRole.CUSTOMER).build();
        when(userService.getById(1L)).thenReturn(response);

        mockMvc.perform(get("/api/v1/users/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1));
    }

    @Test
    void getAll_shouldReturn200() throws Exception {
        when(userService.getAll()).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
