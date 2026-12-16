package com.medirandevu.auth.controller;

import com.medirandevu.auth.config.GlobalExceptionHandler;
import com.medirandevu.auth.dto.UserResponse;
import com.medirandevu.auth.exception.UserNotFoundException;
import com.medirandevu.auth.service.interfaces.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Service-to-service endpoint used by doctor-service. Standalone MockMvc like AuthControllerTest,
 * so SecurityConfig (/internal/** permitAll) is not part of this test.
 */
@ExtendWith(MockitoExtension.class)
class InternalControllerTest {

    @Mock AuthService authService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new InternalController(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void getUser_returnsIdEmailAndRole() throws Exception {
        when(authService.getCurrentUser(7L)).thenReturn(new UserResponse(7L, "doc@example.com", "DOCTOR"));

        mockMvc.perform(get("/internal/users/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.email").value("doc@example.com"))
                .andExpect(jsonPath("$.role").value("DOCTOR"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void getUser_returns404WhenUserDoesNotExist() throws Exception {
        when(authService.getCurrentUser(99L)).thenThrow(new UserNotFoundException(99L));

        mockMvc.perform(get("/internal/users/99"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getUser_returns400ForNonNumericId() throws Exception {
        mockMvc.perform(get("/internal/users/abc"))
                .andExpect(status().isBadRequest());
    }
}
