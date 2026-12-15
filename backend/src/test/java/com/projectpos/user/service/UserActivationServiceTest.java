package com.projectpos.user.service;

import com.projectpos.user.entity.AppUser;
import com.projectpos.user.entity.UserActivationToken;
import com.projectpos.user.repository.UserActivationTokenRepository;
import com.projectpos.user.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserActivationServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserActivationTokenRepository tokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserActivationService activationService;

    private AppUser user;
    private UserActivationToken token;

    @BeforeEach
    void setUp() {
        user = new AppUser();
        user.setId(1);
        user.setActive(false);

        token = new UserActivationToken();
        token.setUser(user);
        token.setExpiresAt(
                Instant.now().plus(1, ChronoUnit.HOURS)
        );
    }

    private void mockExistingInvitation() {

        when(tokenRepository.findUserIdByTokenHash(anyString()))
                .thenReturn(Optional.of(1));

        when(userRepository.findByIdForUpdate(1))
                .thenReturn(Optional.of(user));

        when(tokenRepository.findByTokenHash(anyString()))
                .thenReturn(Optional.of(token));
    }

    @Test
    void shouldActivateUserWithValidToken() {

        mockExistingInvitation();

        when(passwordEncoder.encode("4829"))
                .thenReturn("hashed-pin");

        activationService.activateUser(
                "valid-test-token", "4829"
        );

        assertTrue(user.getActive());
        assertEquals("hashed-pin", user.getPinHash());
        assertNotNull(token.getUsedAt());

        verify(userRepository).save(user);
        verify(tokenRepository).save(token);
    }

    @Test
    void shouldRejectExpiredToken() {

        token.setExpiresAt(
                Instant.now().minus(1, ChronoUnit.HOURS)
        );

        mockExistingInvitation();

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "expired-token", "4829"
                )
        );

        assertFalse(user.getActive());
        verifyNoInteractions(passwordEncoder);
        verify(userRepository, never()).save(any());
        verify(tokenRepository, never()).save(any());
    }

    @Test
    void shouldRejectAlreadyUsedToken() {

        token.setUsedAt(Instant.now());

        mockExistingInvitation();

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "already-used-token", "4829"
                )
        );

        assertFalse(user.getActive());
        verifyNoInteractions(passwordEncoder);
        verify(userRepository, never()).save(any());
        verify(tokenRepository, never()).save(any());
    }

    @Test
    void shouldRejectInvalidPin() {

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "valid-token", "12345"
                )
        );

        assertFalse(user.getActive());

        verifyNoInteractions(
                tokenRepository,
                userRepository,
                passwordEncoder
        );
    }

    @Test
    void shouldRejectNullToken() {

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        null, "4829"
                )
        );

        verifyNoInteractions(
                tokenRepository,
                userRepository,
                passwordEncoder
        );
    }

    @Test
    void shouldRejectBlankToken() {

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "   ", "4829"
                )
        );

        verifyNoInteractions(
                tokenRepository,
                userRepository,
                passwordEncoder
        );
    }

    @Test
    void shouldRejectUnknownToken() {

        when(tokenRepository.findUserIdByTokenHash(anyString()))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "unknown-token", "4829"
                )
        );

        verifyNoInteractions(
                userRepository,
                passwordEncoder
        );

        verify(tokenRepository, never())
                .findByTokenHash(anyString());
    }

    @Test
    void shouldRejectMissingUser() {

        when(tokenRepository.findUserIdByTokenHash(anyString()))
                .thenReturn(Optional.of(1));

        when(userRepository.findByIdForUpdate(1))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "valid-token", "4829"
                )
        );

        verifyNoInteractions(passwordEncoder);

        verify(tokenRepository, never())
                .findByTokenHash(anyString());

        verify(userRepository, never()).save(any());
    }

    @Test
    void shouldRejectTokenMissingAfterUserLock() {

        when(tokenRepository.findUserIdByTokenHash(anyString()))
                .thenReturn(Optional.of(1));

        when(userRepository.findByIdForUpdate(1))
                .thenReturn(Optional.of(user));

        when(tokenRepository.findByTokenHash(anyString()))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "valid-token", "4829"
                )
        );

        assertFalse(user.getActive());

        verifyNoInteractions(passwordEncoder);
        verify(userRepository, never()).save(any());
    }

    @Test
    void shouldRejectTokenBelongingToAnotherUser() {

        AppUser anotherUser = new AppUser();
        anotherUser.setId(2);

        token.setUser(anotherUser);

        mockExistingInvitation();

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "invalid-token", "4829"
                )
        );

        assertFalse(user.getActive());

        verifyNoInteractions(passwordEncoder);
        verify(userRepository, never()).save(any());
        verify(tokenRepository, never()).save(any());
    }

    @Test
    void shouldRejectAlreadyActiveUser() {

        user.setActive(true);
        user.setPinHash("existing-hash");

        mockExistingInvitation();

        assertThrows(
                IllegalStateException.class,
                () -> activationService.activateUser(
                        "valid-token", "4829"
                )
        );

        assertEquals("existing-hash", user.getPinHash());
        assertNull(token.getUsedAt());

        verifyNoInteractions(passwordEncoder);
        verify(userRepository, never()).save(any());
        verify(tokenRepository, never()).save(any());
    }

    @Test
    void shouldLockUserBeforeToken() {

        mockExistingInvitation();

        when(passwordEncoder.encode("4829"))
                .thenReturn("hashed-pin");

        activationService.activateUser(
                "valid-token", "4829"
        );

        InOrder inOrder = inOrder(
                tokenRepository,
                userRepository
        );

        inOrder.verify(tokenRepository)
                .findUserIdByTokenHash(anyString());

        inOrder.verify(userRepository)
                .findByIdForUpdate(1);

        inOrder.verify(tokenRepository)
                .findByTokenHash(anyString());
    }
}