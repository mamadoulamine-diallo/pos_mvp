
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

    @Test
    void shouldActivateUserWithValidToken() {

        String rawToken = "valid-test-token";

        when(tokenRepository.findByTokenHash(anyString()))
                .thenReturn(Optional.of(token));

        when(passwordEncoder.encode("4829"))
                .thenReturn("hashed-pin");

        activationService.activateUser(rawToken, "4829");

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

        when(tokenRepository.findByTokenHash(anyString()))
                .thenReturn(Optional.of(token));

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "expired-token", "4829"
                )
        );

        assertFalse(user.getActive());
        verifyNoInteractions(passwordEncoder);
        verify(userRepository, never()).save(any());
    }

    @Test
    void shouldRejectAlreadyUsedToken() {

        token.setUsedAt(Instant.now());

        when(tokenRepository.findByTokenHash(anyString()))
                .thenReturn(Optional.of(token));

        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        "already-used-token", "4829"
                )
        );

        assertFalse(user.getActive());
        verifyNoInteractions(passwordEncoder);
        verify(userRepository, never()).save(any());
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
                passwordEncoder
        );

        verify(userRepository, never()).save(any());
    }

}
