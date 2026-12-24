package com.medirandevu.auth.controller;

import com.medirandevu.common.security.CurrentUser;
import com.medirandevu.auth.dto.*;
import com.medirandevu.auth.service.classes.CookieService;
import com.medirandevu.auth.service.interfaces.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final CookieService cookieService;

    // Only reachable with a token whose role is ADMIN (ROLE_ADMIN authority set by JwtAuthFilter);
    // other authenticated users get 403 from GlobalExceptionHandler.
    @PostMapping("/doctors")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> createDoctorAccount(
            @Valid @RequestBody CreateDoctorAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.createDoctorAccount(request));
    }

    // Doctor accounts still waiting for doctor-service to confirm their profile (admin panel)
    @GetMapping("/doctors/pending")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<PendingDoctorResponse>> getPendingDoctors() {
        return ResponseEntity.ok(authService.getPendingDoctors());
    }

    // Sends the account's profile data to doctor-service again; the result arrives through Kafka,
    // so the answer is 202 Accepted, not the outcome
    @PostMapping("/doctors/{id}/profile-retry")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> retryDoctorProfile(@PathVariable Long id) {
        authService.retryDoctorProfile(id);
        return ResponseEntity.accepted().build();
    }

    // Accounts by user id, e.g. GET /api/auth/users?ids=3,7,12. Other services keep only the user id,
    // so the admin panel asks here for an email (today: the doctor being edited). Capped so one call stays small.
    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserResponse>> getUsers(@RequestParam @NotEmpty @Size(max = 100) List<Long> ids) {
        return ResponseEntity.ok(authService.getUsers(ids));
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request){
        UserResponse user = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(user);
    }

    @PostMapping("/login")
    public ResponseEntity<UserResponse> login(@Valid @RequestBody LoginRequest request){
        LoginResult result = authService.login(request);
        ResponseCookie cookie = cookieService.createAccessCookie(result.token());

        // The JWT travels only in the HttpOnly Set-Cookie header; the body contains user info, not the token.
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(result.user());
    }

    // The user id comes from the token (JwtAuthFilter puts the "sub" claim into the principal name),
    // never from the request, so a user can only change their own account.
    @PutMapping("/me")
    public ResponseEntity<UserResponse> update(@Valid @RequestBody UpdateUserRequest request,
                                               Authentication authentication) {
        Long userId = CurrentUser.id(authentication);
        LoginResult result = authService.updateCurrentUser(userId, request);

        // A new token replaces the cookie, so the email claim in it matches the account again.
        ResponseCookie cookie = cookieService.createAccessCookie(result.token());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(result.user());
    }

    // Stateless logout: tell the browser to drop the cookie. There is no server-side
    // revocation, so a copied token stays valid until it expires.
    @PostMapping("/logout")
    public ResponseEntity<Void> logOut(){
        ResponseCookie cookie = cookieService.clearAccessCookie();

        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(Authentication authentication) {
        Long userId = CurrentUser.id(authentication);
        return ResponseEntity.ok(authService.getCurrentUser(userId));
    }

}

