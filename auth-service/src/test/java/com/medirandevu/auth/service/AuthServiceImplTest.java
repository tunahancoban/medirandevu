package com.medirandevu.auth.service;

import com.medirandevu.auth.dto.CreateDoctorAccountRequest;
import com.medirandevu.auth.entity.AccountStatus;
import com.medirandevu.auth.entity.OutboxEvent;
import com.medirandevu.auth.entity.OutboxEventType;
import com.medirandevu.auth.repository.OutboxEventRepository;
import com.medirandevu.common.event.DoctorAccountCreatedEvent;
import com.medirandevu.common.security.Role;
import com.medirandevu.auth.dto.LoginRequest;
import com.medirandevu.auth.dto.LoginResult;
import com.medirandevu.auth.dto.RegisterRequest;
import com.medirandevu.auth.dto.UpdateUserRequest;
import com.medirandevu.auth.dto.UserResponse;
import com.medirandevu.auth.entity.User;
import com.medirandevu.auth.exception.AccountPendingException;
import com.medirandevu.auth.exception.EmailAlreadyExistsException;
import com.medirandevu.auth.exception.ProfileRetryNotPossibleException;
import com.medirandevu.auth.exception.IncorrectPasswordException;
import com.medirandevu.auth.exception.InvalidCredentialsException;
import com.medirandevu.auth.exception.UserNotFoundException;
import com.medirandevu.auth.repository.UserRepository;
import com.medirandevu.auth.service.classes.AuthServiceImpl;
import com.medirandevu.auth.service.classes.JwtService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock UserRepository userRepository;
    @Mock OutboxEventRepository eventRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    // A real mapper, so the test checks the JSON that is actually written
    @Spy JsonMapper jsonMapper = JsonMapper.builder().build();

    @InjectMocks AuthServiceImpl authService;

    private static User user(boolean enabled) {
        return User.builder()
                .id(1L)
                .email("ali@example.com")
                .passwordHash("hashed")
                .role(Role.PATIENT)
                .enabled(enabled)
                .build();
    }

    @Nested
    class Register {

        @Test
        void savesNormalizedEmailHashedPasswordAndPatientRole() {
            when(userRepository.existsByEmail("ali@example.com")).thenReturn(false);
            when(passwordEncoder.encode("secret1")).thenReturn("hashed");
            when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(1L);
                return u;
            });

            UserResponse response = authService.register(new RegisterRequest("  Ali@Example.COM ", "secret1"));

            ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(captor.capture());
            User saved = captor.getValue();
            assertThat(saved.getEmail()).isEqualTo("ali@example.com");
            assertThat(saved.getPasswordHash()).isEqualTo("hashed");
            assertThat(saved.getRole()).isEqualTo(Role.PATIENT);
            assertThat(saved.isEnabled()).isTrue();
            // Patients can log in right away
            assertThat(saved.getStatus()).isEqualTo(AccountStatus.ACTIVE);

            assertThat(response).isEqualTo(new UserResponse(1L, "ali@example.com", "PATIENT"));
        }

        @Test
        void throwsWhenEmailAlreadyExists() {
            when(userRepository.existsByEmail("ali@example.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.register(new RegisterRequest("ALI@example.com", "secret1")))
                    .isInstanceOf(EmailAlreadyExistsException.class)
                    .hasMessageContaining("ali@example.com");

            verify(userRepository, never()).save(any());
            verifyNoInteractions(passwordEncoder);
        }
    }

    @Nested
    class CreateDoctorAccount {

        private final CreateDoctorAccountRequest request = new CreateDoctorAccountRequest(
                "  Doctor@Example.COM ", "secret123", 3L, "Ayşe", "Yılmaz", "Uzm. Dr.");

        @Test
        void savesDoctorAndWritesAccountCreatedEventToOutbox() {
            when(userRepository.existsByEmail("doctor@example.com")).thenReturn(false);
            when(passwordEncoder.encode("secret123")).thenReturn("hashed");
            when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(2L);
                return u;
            });

            UserResponse response = authService.createDoctorAccount(request);

            ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(userCaptor.capture());
            User saved = userCaptor.getValue();
            assertThat(saved.getEmail()).isEqualTo("doctor@example.com");
            assertThat(saved.getPasswordHash()).isEqualTo("hashed");
            assertThat(saved.getRole()).isEqualTo(Role.DOCTOR);
            // Blocked from login until doctor-service confirms the profile
            assertThat(saved.getStatus()).isEqualTo(AccountStatus.PENDING_PROFILE);
            assertThat(response).isEqualTo(new UserResponse(2L, "doctor@example.com", "DOCTOR"));

            ArgumentCaptor<OutboxEvent> eventCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
            verify(eventRepository).save(eventCaptor.capture());
            OutboxEvent outboxEvent = eventCaptor.getValue();
            assertThat(outboxEvent.getEventType()).isEqualTo(OutboxEventType.DOCTOR_ACCOUNT_CREATED);
            assertThat(outboxEvent.getSentAt()).isNull();
            // Lets an admin find this event again to resend it
            assertThat(outboxEvent.getAggregateId()).isEqualTo(2L);
            // The payload must carry the new account's id and the profile fields, never the email or password
            assertThat(jsonMapper.readValue(outboxEvent.getPayload(), DoctorAccountCreatedEvent.class))
                    .isEqualTo(new DoctorAccountCreatedEvent(2L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr."));
            assertThat(outboxEvent.getPayload()).doesNotContain("doctor@example.com", "secret123", "hashed");
        }

        @Test
        void duplicateEmailWritesNoOutboxEvent() {
            when(userRepository.existsByEmail("doctor@example.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.createDoctorAccount(request))
                    .isInstanceOf(EmailAlreadyExistsException.class);

            verify(userRepository, never()).save(any());
            verifyNoInteractions(eventRepository);
        }
    }

    @Nested
    class Login {

        @Test
        void returnsTokenAndUserForValidCredentials() {
            User user = user(true);
            when(userRepository.findByEmail("ali@example.com")).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("secret1", "hashed")).thenReturn(true);
            when(jwtService.generateToken(user)).thenReturn("jwt");

            LoginResult result = authService.login(new LoginRequest(" ALI@example.com ", "secret1"));

            assertThat(result.token()).isEqualTo("jwt");
            assertThat(result.user()).isEqualTo(new UserResponse(1L, "ali@example.com", "PATIENT"));
        }

        @Test
        void throwsWhenUserNotFound() {
            when(userRepository.findByEmail("ali@example.com")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.login(new LoginRequest("ali@example.com", "secret1")))
                    .isInstanceOf(InvalidCredentialsException.class);

            verifyNoInteractions(jwtService);
        }

        @Test
        void throwsWhenPasswordDoesNotMatch() {
            when(userRepository.findByEmail("ali@example.com")).thenReturn(Optional.of(user(true)));
            when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

            assertThatThrownBy(() -> authService.login(new LoginRequest("ali@example.com", "wrong")))
                    .isInstanceOf(InvalidCredentialsException.class);

            verifyNoInteractions(jwtService);
        }

        @Test
        void throwsWhenUserDisabledWithoutCheckingPassword() {
            when(userRepository.findByEmail("ali@example.com")).thenReturn(Optional.of(user(false)));

            assertThatThrownBy(() -> authService.login(new LoginRequest("ali@example.com", "secret1")))
                    .isInstanceOf(InvalidCredentialsException.class);

            verify(passwordEncoder, never()).matches(anyString(), anyString());
            verifyNoInteractions(jwtService);
        }

        @Test
        void pendingAccountWithCorrectPasswordGetsAccountPending() {
            User pending = user(true);
            pending.setStatus(AccountStatus.PENDING_PROFILE);
            when(userRepository.findByEmail("ali@example.com")).thenReturn(Optional.of(pending));
            when(passwordEncoder.matches("secret1", "hashed")).thenReturn(true);

            assertThatThrownBy(() -> authService.login(new LoginRequest("ali@example.com", "secret1")))
                    .isInstanceOf(AccountPendingException.class);

            verifyNoInteractions(jwtService);
        }

        @Test
        void pendingAccountWithWrongPasswordGetsInvalidCredentials() {
            // The status check runs after the password check, so a stranger
            // cannot learn that this email is a pending doctor account.
            User pending = user(true);
            pending.setStatus(AccountStatus.PENDING_PROFILE);
            when(userRepository.findByEmail("ali@example.com")).thenReturn(Optional.of(pending));
            when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

            assertThatThrownBy(() -> authService.login(new LoginRequest("ali@example.com", "wrong")))
                    .isInstanceOf(InvalidCredentialsException.class);

            verifyNoInteractions(jwtService);
        }
    }

    @Nested
    class GetCurrentUser {

        @Test
        void returnsUserResponse() {
            when(userRepository.findById(1L)).thenReturn(Optional.of(user(true)));

            assertThat(authService.getCurrentUser(1L))
                    .isEqualTo(new UserResponse(1L, "ali@example.com", "PATIENT"));
        }

        @Test
        void throwsWhenUserMissing() {
            when(userRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.getCurrentUser(99L))
                    .isInstanceOf(UserNotFoundException.class)
                    .hasMessageContaining("99");
        }
    }

    @Nested
    class UpdateCurrentUser {

        private User existing;

        private void givenUserWithCorrectPassword() {
            existing = user(true);
            when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
            when(passwordEncoder.matches("current1", "hashed")).thenReturn(true);
        }

        private void givenSaveReturnsEntityAndToken() {
            when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
            when(jwtService.generateToken(any(User.class))).thenReturn("new-token");
        }

        @Test
        void changesNormalizedEmailAndReturnsNewToken() {
            givenUserWithCorrectPassword();
            givenSaveReturnsEntityAndToken();
            when(userRepository.existsByEmail("veli@example.com")).thenReturn(false);

            LoginResult result = authService.updateCurrentUser(1L,
                    new UpdateUserRequest(" Veli@Example.com ", null, "current1"));

            assertThat(existing.getEmail()).isEqualTo("veli@example.com");
            assertThat(existing.getPasswordHash()).isEqualTo("hashed");
            assertThat(result.token()).isEqualTo("new-token");
            assertThat(result.user().email()).isEqualTo("veli@example.com");
        }

        @Test
        void changesPasswordHashOnly() {
            givenUserWithCorrectPassword();
            givenSaveReturnsEntityAndToken();
            when(passwordEncoder.encode("newSecret1")).thenReturn("new-hash");

            authService.updateCurrentUser(1L, new UpdateUserRequest(null, "newSecret1", "current1"));

            assertThat(existing.getPasswordHash()).isEqualTo("new-hash");
            assertThat(existing.getEmail()).isEqualTo("ali@example.com");
            verify(userRepository, never()).existsByEmail(anyString());
        }

        @Test
        void keepingTheSameEmailIsNotAConflict() {
            givenUserWithCorrectPassword();
            givenSaveReturnsEntityAndToken();

            authService.updateCurrentUser(1L, new UpdateUserRequest("ALI@example.com", null, "current1"));

            verify(userRepository, never()).existsByEmail(anyString());
        }

        @Test
        void neverChangesRoleOrEnabled() {
            givenUserWithCorrectPassword();
            givenSaveReturnsEntityAndToken();
            when(passwordEncoder.encode("newSecret1")).thenReturn("new-hash");

            authService.updateCurrentUser(1L, new UpdateUserRequest(null, "newSecret1", "current1"));

            assertThat(existing.getRole()).isEqualTo(Role.PATIENT);
            assertThat(existing.isEnabled()).isTrue();
        }

        @Test
        void rejectsWrongCurrentPasswordWithoutSaving() {
            existing = user(true);
            when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
            when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

            assertThatThrownBy(() -> authService.updateCurrentUser(1L,
                    new UpdateUserRequest("veli@example.com", null, "wrong")))
                    .isInstanceOf(IncorrectPasswordException.class);

            assertThat(existing.getEmail()).isEqualTo("ali@example.com");
            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        void rejectsEmailTakenByAnotherUser() {
            givenUserWithCorrectPassword();
            when(userRepository.existsByEmail("veli@example.com")).thenReturn(true);

            assertThatThrownBy(() -> authService.updateCurrentUser(1L,
                    new UpdateUserRequest("veli@example.com", null, "current1")))
                    .isInstanceOf(EmailAlreadyExistsException.class);

            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        void throwsWhenUserNoLongerExists() {
            when(userRepository.findById(1L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.updateCurrentUser(1L,
                    new UpdateUserRequest(null, "newSecret1", "current1")))
                    .isInstanceOf(UserNotFoundException.class);
        }
    }

    @Test
    void getUsersMapsFoundUsersWithoutPasswordHash() {
        when(userRepository.findAllById(java.util.List.of(1L, 99L))).thenReturn(java.util.List.of(user(true)));

        assertThat(authService.getUsers(java.util.List.of(1L, 99L)))
                .containsExactly(new UserResponse(1L, "ali@example.com", "PATIENT"));
    }

    @Nested
    class DoctorProfileReplies {

        private User doctor(AccountStatus status) {
            return User.builder()
                    .id(2L)
                    .email("doctor@example.com")
                    .passwordHash("hashed")
                    .role(Role.DOCTOR)
                    .status(status)
                    .build();
        }

        @Test
        void activateTurnsPendingDoctorActive() {
            User pending = doctor(AccountStatus.PENDING_PROFILE);
            when(userRepository.findById(2L)).thenReturn(Optional.of(pending));

            authService.activateDoctor(2L);

            // No save call needed: the entity is managed, the change is flushed at commit
            assertThat(pending.getStatus()).isEqualTo(AccountStatus.ACTIVE);
            verify(userRepository, never()).delete(any());
        }

        @Test
        void activateLeavesActiveAccountAsItIs() {
            // A redelivered "created" message
            User active = doctor(AccountStatus.ACTIVE);
            when(userRepository.findById(2L)).thenReturn(Optional.of(active));

            authService.activateDoctor(2L);

            assertThat(active.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        }

        @Test
        void activateIgnoresUnknownUser() {
            when(userRepository.findById(2L)).thenReturn(Optional.empty());

            authService.activateDoctor(2L);

            verify(userRepository, never()).delete(any());
        }

        @Test
        void rejectDeletesPendingDoctor() {
            User pending = doctor(AccountStatus.PENDING_PROFILE);
            when(userRepository.findById(2L)).thenReturn(Optional.of(pending));

            authService.deleteRejectedDoctor(2L, "Bölüm bulunamadı: 3");

            verify(userRepository).delete(pending);
        }

        @Test
        void rejectNeverDeletesAnActiveAccount() {
            // A late or wrong rejection must not remove a working account
            when(userRepository.findById(2L)).thenReturn(Optional.of(doctor(AccountStatus.ACTIVE)));

            authService.deleteRejectedDoctor(2L, "Bölüm bulunamadı: 3");

            verify(userRepository, never()).delete(any());
        }

        @Test
        void rejectIgnoresAlreadyDeletedAccount() {
            // A redelivered "rejected" message: the account is gone already
            when(userRepository.findById(2L)).thenReturn(Optional.empty());

            authService.deleteRejectedDoctor(2L, "Bölüm bulunamadı: 3");

            verify(userRepository, never()).delete(any());
        }
    }

    @Nested
    class RetryDoctorProfile {

        private User pendingDoctor() {
            return User.builder().id(2L).email("doctor@example.com").passwordHash("hashed")
                    .role(Role.DOCTOR).status(AccountStatus.PENDING_PROFILE).build();
        }

        @Test
        void queuesTheOriginalPayloadAgain() {
            String payload = "{\"userId\":2,\"departmentId\":3,\"firstName\":\"Ayşe\",\"lastName\":\"Yılmaz\",\"title\":\"Dr.\"}";
            when(userRepository.findById(2L)).thenReturn(Optional.of(pendingDoctor()));
            when(eventRepository.findFirstByAggregateIdAndEventTypeOrderByIdDesc(2L, OutboxEventType.DOCTOR_ACCOUNT_CREATED))
                    .thenReturn(Optional.of(OutboxEvent.builder().id(10L).aggregateId(2L)
                            .eventType(OutboxEventType.DOCTOR_ACCOUNT_CREATED).payload(payload)
                            .sentAt(java.time.LocalDateTime.now()).build()));

            authService.retryDoctorProfile(2L);

            ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
            verify(eventRepository).save(captor.capture());
            OutboxEvent queued = captor.getValue();
            // A new, unsent row: the relay picks it up on its next run
            assertThat(queued.getId()).isNull();
            assertThat(queued.getSentAt()).isNull();
            assertThat(queued.getEventType()).isEqualTo(OutboxEventType.DOCTOR_ACCOUNT_CREATED);
            assertThat(queued.getAggregateId()).isEqualTo(2L);
            assertThat(queued.getPayload()).isEqualTo(payload);
        }

        @Test
        void rejectsAnAccountThatIsNotPending() {
            User active = pendingDoctor();
            active.setStatus(AccountStatus.ACTIVE);
            when(userRepository.findById(2L)).thenReturn(Optional.of(active));

            assertThatThrownBy(() -> authService.retryDoctorProfile(2L))
                    .isInstanceOf(ProfileRetryNotPossibleException.class);

            verify(eventRepository, never()).save(any());
        }

        @Test
        void rejectsWhenThereIsNoProfileDataToSend() {
            when(userRepository.findById(2L)).thenReturn(Optional.of(pendingDoctor()));
            when(eventRepository.findFirstByAggregateIdAndEventTypeOrderByIdDesc(2L, OutboxEventType.DOCTOR_ACCOUNT_CREATED))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.retryDoctorProfile(2L))
                    .isInstanceOf(ProfileRetryNotPossibleException.class)
                    .hasMessageContaining("profil bilgisi bulunamadı");

            verify(eventRepository, never()).save(any());
        }

        @Test
        void unknownUserIsNotFound() {
            when(userRepository.findById(2L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.retryDoctorProfile(2L))
                    .isInstanceOf(UserNotFoundException.class);
        }
    }
}
