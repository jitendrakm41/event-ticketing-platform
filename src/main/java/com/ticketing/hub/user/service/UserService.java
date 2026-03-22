package com.ticketing.hub.user.service;

import com.ticketing.hub.user.dto.UserRequest;
import com.ticketing.hub.user.dto.UserResponse;
import com.ticketing.hub.user.entity.User;

import java.util.List;

public interface UserService {

    UserResponse register(UserRequest request);

    UserResponse getById(Long id);

    UserResponse getByEmail(String email);

    List<UserResponse> getAll();

    // internal usage (used by BookingService, EventService, etc.)
    User getUserEntity(Long id);
}
