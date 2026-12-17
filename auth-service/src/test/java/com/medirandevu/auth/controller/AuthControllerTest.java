package com.medirandevu.auth.controller;

import com.medirandevu.auth.config.GlobalExceptionHandler;
import com.medirandevu.auth.dto.LoginRequest;
import com.medirandevu.auth.dto.LoginResult;
import com.medirandevu.auth.dto.PendingDoctorResponse;
import com.medirandevu.auth.dto.RegisterRequest;
import com.medirandevu.auth.dto.UpdateUserRequest;
import com.medirandevu.auth.dto.UserResponse;
import com.medirandevu.auth.exception.EmailAlreadyExistsException;
import com.medirandevu.auth.exception.IncorrectPasswordException;
import com.medirandevu.auth.exception.AccountPendingException;
import com.medirandevu.auth.exception.InvalidCredentialsException;
import com.medirandevu.auth.exception.ProfileRetryNotPossibleException;
import com.medirandevu.auth.exception.UserNotFoundException;
import com.medirandevu.auth.service.classes.CookieService;
import com.medirandevu.auth.service.interfaces.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Spring context açmadan, controller + GlobalExceptionHandler'ı standalone MockMvc ile test eder.
 * Güvenlik filtresi bu katmanda yoktur; JwtAuthFilterTest ayrıca test eder.
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock AuthService authService;
    @Mock CookieService cookieService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService, cookieService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    // ---------- register ----------

    @Test
    void register_returns201WithUser() throws Exception {
        when(authService.register(new RegisterRequest("ali@example.com", "secret12")))
                .thenReturn(new UserResponse(1L, "ali@example.com", "PATIENT"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"secret12\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("ali@example.com"))
                .andExpect(jsonPath("$.role").value("PATIENT"));
    }

    @Test
    void register_returns400WithFieldErrorsForInvalidBody() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());

        verifyNoInteractions(authService);
    }

    @Test
    void register_returns400ForMalformedJson() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bozuk"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));
    }

    @Test
    void register_returns409WhenEmailExists() throws Exception {
        when(authService.register(any())).thenThrow(new EmailAlreadyExistsException("ali@example.com"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"secret12\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Email already exists"))
                .andExpect(jsonPath("$.detail").value(containsString("ali@example.com")));
    }

    @Test
    void register_returns409OnDataIntegrityViolation() throws Exception {
        when(authService.register(any())).thenThrow(new DataIntegrityViolationException("duplicate key"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"secret12\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"));
    }

    @Test
    void register_returns500WithoutLeakingDetailsOnUnexpectedError() throws Exception {
        when(authService.register(any())).thenThrow(new RuntimeException("db password=xyz"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"secret12\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Internal error"))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("xyz"))));
    }

    // ---------- login ----------

    @Test
    void login_returns200WithUserAndSetsCookie() throws Exception {
        UserResponse user = new UserResponse(1L, "ali@example.com", "PATIENT");
        when(authService.login(new LoginRequest("ali@example.com", "secret12")))
                .thenReturn(new LoginResult("jwt", user));
        when(cookieService.createAccessCookie("jwt"))
                .thenReturn(ResponseCookie.from("access_token", "jwt").httpOnly(true).path("/").build());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"secret12\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("access_token=jwt")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(jsonPath("$.email").value("ali@example.com"))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void login_returns401ForInvalidCredentials() throws Exception {
        when(authService.login(any())).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Invalid credentials"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void login_returns403WithTurkishDetailWhileProfilePending() throws Exception {
        when(authService.login(any())).thenThrow(new AccountPendingException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"doktor@example.com\",\"password\":\"secret12\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Account pending"))
                .andExpect(jsonPath("$.detail").value("Hesabınız hazırlanıyor. Lütfen birkaç saniye sonra tekrar deneyin."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void login_returns400WhenPasswordBlank() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ali@example.com\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());

        verifyNoInteractions(authService);
    }

    // ---------- logout ----------

    @Test
    void logout_returns204AndClearsCookie() throws Exception {
        when(cookieService.clearAccessCookie())
                .thenReturn(ResponseCookie.from("access_token", "").maxAge(0).path("/").build());

        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));
    }

    // ---------- me ----------

    @Test
    void me_returnsCurrentUserFromAuthenticationName() throws Exception {
        when(authService.getCurrentUser(5L)).thenReturn(new UserResponse(5L, "doc@example.com", "DOCTOR"));

        mockMvc.perform(get("/api/auth/me")
                        .principal(new UsernamePasswordAuthenticationToken("5", null, List.of())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.role").value("DOCTOR"));
    }

    @Test
    void me_returns404WhenUserNoLongerExists() throws Exception {
        when(authService.getCurrentUser(5L)).thenThrow(new UserNotFoundException(5L));

        mockMvc.perform(get("/api/auth/me")
                        .principal(new UsernamePasswordAuthenticationToken("5", null, List.of())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("User not found"));
    }

    // ---------- framework errors (must not fall through to 500) ----------

    @Test
    void wrongHttpMethod_returns405() throws Exception {
        mockMvc.perform(get("/api/auth/login"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.title").value("Method not allowed"));
    }

    @Test
    void unknownPath_returns404() throws Exception {
        mockMvc.perform(get("/api/auth/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not found"));
    }

    // ---------- update ----------

    private static UsernamePasswordAuthenticationToken asUser(String id) {
        return new UsernamePasswordAuthenticationToken(id, null, List.of());
    }

    @Test
    void update_usesIdFromTokenAndRenewsCookie() throws Exception {
        UpdateUserRequest body = new UpdateUserRequest("veli@example.com", null, "current1");
        when(authService.updateCurrentUser(5L, body))
                .thenReturn(new LoginResult("new-token", new UserResponse(5L, "veli@example.com", "PATIENT")));
        when(cookieService.createAccessCookie("new-token"))
                .thenReturn(ResponseCookie.from("access_token", "new-token").build());

        mockMvc.perform(put("/api/auth/me")
                        .principal(asUser("5"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"veli@example.com\",\"currentPassword\":\"current1\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("new-token")))
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.email").value("veli@example.com"))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void update_returns400WhenNothingToChange() throws Exception {
        mockMvc.perform(put("/api/auth/me")
                        .principal(asUser("5"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"current1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.anyChangeRequested").exists());

        verifyNoInteractions(authService);
    }

    @Test
    void update_returns400WhenCurrentPasswordMissingOrNewPasswordTooShort() throws Exception {
        mockMvc.perform(put("/api/auth/me")
                        .principal(asUser("5"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").exists())
                .andExpect(jsonPath("$.errors.newPassword").exists());

        verifyNoInteractions(authService);
    }

    @Test
    void update_returns400NotUnauthorizedForWrongCurrentPassword() throws Exception {
        when(authService.updateCurrentUser(eq(5L), any())).thenThrow(new IncorrectPasswordException());

        mockMvc.perform(put("/api/auth/me")
                        .principal(asUser("5"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"newSecret1\",\"currentPassword\":\"wrong\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Incorrect password"));
    }

    @Test
    void update_returns409WhenEmailTaken() throws Exception {
        when(authService.updateCurrentUser(eq(5L), any()))
                .thenThrow(new EmailAlreadyExistsException("veli@example.com"));

        mockMvc.perform(put("/api/auth/me")
                        .principal(asUser("5"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"veli@example.com\",\"currentPassword\":\"current1\"}"))
                .andExpect(status().isConflict());
    }

    // ---------- users (admin lookup) ----------

    @Test
    void users_returnsEmailsForTheGivenIds() throws Exception {
        when(authService.getUsers(List.of(3L, 7L))).thenReturn(List.of(
                new UserResponse(3L, "dr3@example.com", "DOCTOR"),
                new UserResponse(7L, "dr7@example.com", "DOCTOR")));

        mockMvc.perform(get("/api/auth/users").param("ids", "3,7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("dr3@example.com"))
                .andExpect(jsonPath("$[1].id").value(7));
    }

    @Test
    void users_returns400ForMoreThan100Ids() throws Exception {
        String ids = String.join(",", java.util.stream.LongStream.rangeClosed(1, 101).mapToObj(Long::toString).toList());

        mockMvc.perform(get("/api/auth/users").param("ids", ids))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void users_returns400WithoutIdsOrForNonNumericIds() throws Exception {
        mockMvc.perform(get("/api/auth/users")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/auth/users").param("ids", "abc")).andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    // ---------- pending doctor accounts ----------

    @Test
    void pendingDoctors_returnsTheList() throws Exception {
        when(authService.getPendingDoctors())
                .thenReturn(List.of(new PendingDoctorResponse(102L, "pending@example.com", 420L)));

        mockMvc.perform(get("/api/auth/doctors/pending"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(102))
                .andExpect(jsonPath("$[0].email").value("pending@example.com"))
                .andExpect(jsonPath("$[0].waitingSeconds").value(420));
    }

    @Test
    void profileRetry_returns202() throws Exception {
        mockMvc.perform(post("/api/auth/doctors/102/profile-retry"))
                .andExpect(status().isAccepted());

        verify(authService).retryDoctorProfile(102L);
    }

    @Test
    void profileRetry_returns409WithReasonWhenNotPossible() throws Exception {
        doThrow(new ProfileRetryNotPossibleException("Bu hesap profil beklemiyor."))
                .when(authService).retryDoctorProfile(102L);

        mockMvc.perform(post("/api/auth/doctors/102/profile-retry"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Bu hesap profil beklemiyor."));
    }
}
