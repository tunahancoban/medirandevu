package com.medirandevu.auth.service.classes;

import com.medirandevu.common.security.Role;
import com.medirandevu.auth.dto.*;
import com.medirandevu.auth.entity.User;
import com.medirandevu.auth.exception.EmailAlreadyExistsException;
import com.medirandevu.auth.exception.IncorrectPasswordException;
import com.medirandevu.auth.exception.InvalidCredentialsException;
import com.medirandevu.auth.exception.UserNotFoundException;
import com.medirandevu.auth.repository.UserRepository;
import com.medirandevu.auth.service.interfaces.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;


@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    /** Public self-registration always creates a PATIENT, so callers cannot choose their role. */
    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        return createUser(request.email(), request.password(), Role.PATIENT);
    }

    /** Doctor accounts are created by an admin only (enforced in AuthController via @PreAuthorize). */
    @Override
    @Transactional
    public UserResponse createDoctorAccount(CreateDoctorAccountRequest request) {
        return createUser(request.email(), request.password(), Role.DOCTOR);
    }

    private UserResponse createUser(String rawEmail, String rawPassword, Role role) {
        // Normalize so "Ali@Example.com " and "ali@example.com" are the same account.
        String email = rawEmail.trim().toLowerCase();

        // Fast, friendly check. Two concurrent requests can still both pass it; the UNIQUE
        // constraint on users.email then rejects the second one, and GlobalExceptionHandler
        // maps that DataIntegrityViolationException to 409 as well.
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException(email);
        }

        // Only the BCrypt hash is stored, never the plain password.
        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(role)
                .build();
        return toResponse(userRepository.save(user));
    }

    /**
     * Checks the credentials and issues a JWT. The controller puts the token into the
     * cookie; only the user data goes into the response body.
     */
    @Transactional
    public LoginResult login(LoginRequest request){
        String email = request.email().trim().toLowerCase();

        // Unknown email, disabled account and wrong password all end in the same
        // InvalidCredentialsException, so the response doesn't reveal which emails are registered.
        // The enabled check runs first, so disabled accounts skip the costly BCrypt comparison.
        User user = userRepository.findByEmail(email)
                .filter(User::isEnabled)
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);

        return new LoginResult(jwtService.generateToken(user), toResponse(user));

    }

    /**
     * Changes the caller's own email and/or password after checking the current password.
     *
     * <p>Returns a fresh token as well: the old one still carries the old email claim.
     * Role and enabled flag are never touched here.
     */
    @Override
    @Transactional
    public LoginResult updateCurrentUser(Long userId, UpdateUserRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new IncorrectPasswordException();
        }

        if (request.email() != null && !request.email().isBlank()) {
            String email = request.email().trim().toLowerCase();
            // Same check as registration; the UNIQUE constraint still catches a concurrent race.
            if (!email.equals(user.getEmail()) && userRepository.existsByEmail(email)) {
                throw new EmailAlreadyExistsException(email);
            }
            user.setEmail(email);
        }

        if (request.newPassword() != null && !request.newPassword().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        }

        // saveAndFlush so a UNIQUE violation surfaces here (409) instead of at commit time.
        User saved = userRepository.saveAndFlush(user);
        return new LoginResult(jwtService.generateToken(saved), toResponse(saved));
    }

    public UserResponse getCurrentUser(Long userId){
        return userRepository.findById(userId).map(this::toResponse).orElseThrow(()-> new UserNotFoundException(userId));
    }

    /**
     * Users by id, for admin screens that show emails next to doctor or patient profiles.
     * Unknown ids are left out; the order of the result is not guaranteed.
     */
    @Override
    public List<UserResponse> getUsers(List<Long> ids) {
        return userRepository.findAllById(ids).stream().map(this::toResponse).toList();
    }

    // Maps the entity to a DTO so the password hash never leaves the service layer.
    private UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getRole().name());
    }
}
