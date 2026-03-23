package com.ticketing.hub.auth.controller;

import com.ticketing.hub.auth.dto.AuthRequest;
import com.ticketing.hub.auth.dto.AuthResponse;
import com.ticketing.hub.common.dto.ApiResponse;
import com.ticketing.hub.common.security.JwtService;
import com.ticketing.hub.user.dto.UserRequest;
import com.ticketing.hub.user.dto.UserResponse;
import com.ticketing.hub.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Authentication APIs")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserService userService;

    @PostMapping("/register")
    @Operation(summary = "Register a new user and return JWT token")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody UserRequest request) {
        UserResponse user = userService.register(request);

        String token = jwtService.generateToken(user.getEmail(),
                Map.of("userId", user.getId(), "role", user.getRole().name()));

        AuthResponse authResponse = AuthResponse.builder()
                .token(token)
                .userId(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .build();

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("User registered", authResponse));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate and return JWT token")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody AuthRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));
        } catch (BadCredentialsException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Invalid email or password"));
        }

        // Authentication succeeded — load user and generate token
        UserResponse user = userService.getByEmail(request.getEmail());

        String token = jwtService.generateToken(user.getEmail(),
                Map.of("userId", user.getId(), "role", user.getRole().name()));

        AuthResponse authResponse = AuthResponse.builder()
                .token(token)
                .userId(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .build();

        return ResponseEntity.ok(ApiResponse.ok("Login successful", authResponse));
    }
}
