package com.medirandevu.auth.service.interfaces;

import com.medirandevu.auth.dto.*;

import java.util.List;

public interface AuthService {
    UserResponse register(RegisterRequest request);
    LoginResult login(LoginRequest request);
    UserResponse getCurrentUser(Long userId);
    List<UserResponse> getUsers(List<Long> ids);
    UserResponse createDoctorAccount(CreateDoctorAccountRequest request);
    LoginResult updateCurrentUser(Long userId, UpdateUserRequest request);
    void activateDoctor(Long userId);
    void deleteRejectedDoctor(Long userId, String reason);
    List<PendingDoctorResponse> getPendingDoctors();
    void retryDoctorProfile(Long userId);
}
