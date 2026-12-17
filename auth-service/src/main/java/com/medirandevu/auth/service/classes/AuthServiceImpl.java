package com.medirandevu.auth.service.classes;

import com.medirandevu.auth.entity.AccountStatus;
import com.medirandevu.auth.entity.OutboxEvent;
import com.medirandevu.auth.entity.OutboxEventType;
import com.medirandevu.auth.repository.OutboxEventRepository;
import com.medirandevu.common.security.Role;
import com.medirandevu.common.event.DoctorAccountCreatedEvent;
import com.medirandevu.auth.dto.*;
import com.medirandevu.auth.entity.User;
import com.medirandevu.auth.exception.AccountPendingException;
import com.medirandevu.auth.exception.EmailAlreadyExistsException;
import com.medirandevu.auth.exception.IncorrectPasswordException;
import com.medirandevu.auth.exception.InvalidCredentialsException;
import com.medirandevu.auth.exception.ProfileRetryNotPossibleException;
import com.medirandevu.auth.exception.UserNotFoundException;
import com.medirandevu.auth.repository.UserRepository;
import com.medirandevu.auth.service.interfaces.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;


@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {
    private final UserRepository userRepository;
    private final OutboxEventRepository eventRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JsonMapper jsonMapper;

    /** Public self-registration always creates a PATIENT, so callers cannot choose their role. */
    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        return createUser(request.email(), request.password(), Role.PATIENT, AccountStatus.ACTIVE);
    }

    /** Doctor accounts are created by an admin only (enforced in AuthController via @PreAuthorize). */
    @Override
    @Transactional
    public UserResponse createDoctorAccount(CreateDoctorAccountRequest request) {

        UserResponse response = createUser(request.email(), request.password(), Role.DOCTOR, AccountStatus.PENDING_PROFILE);
        DoctorAccountCreatedEvent event = new  DoctorAccountCreatedEvent(response.id(),request.departmentId(), request.firstName(), request.lastName(), request.title());
        String payload = jsonMapper.writeValueAsString(event);
        OutboxEvent outboxEvent = OutboxEvent.builder()
                .eventType(OutboxEventType.DOCTOR_ACCOUNT_CREATED)
                .aggregateId(response.id())
                .payload(payload)
                .build();
        eventRepository.save(outboxEvent);
        return response;

    }

    private UserResponse createUser(String rawEmail, String rawPassword, Role role, AccountStatus status) {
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
                .status(status)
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
        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountPendingException();
        }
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

    /** doctor-service created the profile: the doctor can log in from now on. */
    @Override
    @Transactional
    public void activateDoctor(Long userId) {
        userRepository.findById(userId)
                .filter(u -> u.getStatus() == AccountStatus.PENDING_PROFILE)
                .ifPresentOrElse(
                        u -> {
                            u.setStatus(AccountStatus.ACTIVE);
                            log.info("Doctor account {} activated", userId);
                        },
                        () -> log.info("Doctor account {} is not pending, nothing to activate", userId));
    }

    /** doctor-service rejected the profile: remove the account so no doctor is left without a profile. */
    @Override
    @Transactional
    public void deleteRejectedDoctor(Long userId, String reason) {
        userRepository.findById(userId)
                .filter(u -> u.getStatus() == AccountStatus.PENDING_PROFILE)
                .ifPresentOrElse(
                        u -> {
                            userRepository.delete(u);
                            log.warn("Doctor account {} deleted, profile rejected: {}", userId, reason);
                        },
                        () -> log.info("Doctor account {} is not pending, rejection ignored", userId));
    }

    /** For the admin panel: doctor accounts whose profile has not been confirmed yet. */
    @Override
    public List<PendingDoctorResponse> getPendingDoctors() {
        return userRepository.findPendingDoctors();
    }

    /**
     * Puts the account's original DoctorAccountCreatedEvent into the outbox again. Safe in every
     * case: doctor-service creates the profile, or answers "created" again if it already exists
     * (lost reply), or rejects it if the department is gone (the account is then deleted).
     */
    @Override
    @Transactional
    public void retryDoctorProfile(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new UserNotFoundException(userId));
        if (user.getStatus() != AccountStatus.PENDING_PROFILE) {
            throw new ProfileRetryNotPossibleException("Bu hesap profil beklemiyor.");
        }
        OutboxEvent original = eventRepository
                .findFirstByAggregateIdAndEventTypeOrderByIdDesc(userId, OutboxEventType.DOCTOR_ACCOUNT_CREATED)
                .orElseThrow(() -> new ProfileRetryNotPossibleException(
                        "Bu hesabın profil bilgisi bulunamadı. Hesabı silip doktoru yeniden ekleyin."));
        eventRepository.save(OutboxEvent.builder()
                .eventType(OutboxEventType.DOCTOR_ACCOUNT_CREATED)
                .aggregateId(userId)
                .payload(original.getPayload())
                .build());
        log.info("Doctor account {}: account-created event queued again by an admin", userId);
    }
}
