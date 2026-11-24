
package com.projectpos.user.service;

import com.projectpos.user.entity.AppUser;
import com.projectpos.user.entity.UserRole;
import com.projectpos.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InitialManagerSetupServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserActivationService activationService;

    @InjectMocks
    private InitialManagerSetupService setupService;

    @Test
    void shouldCreateInactiveFirstManager() {

        when(userRepository.existsByRole(UserRole.GERANT))
                .thenReturn(false);

        when(userRepository.saveAndFlush(any(AppUser.class)))
                .thenAnswer(invocation -> {
                    AppUser user = invocation.getArgument(0);
                    user.setId(1);
                    return user;
                });

        when(activationService.createActivationToken(1))
                .thenReturn("activation-token");

        String result = setupService.initializeFirstManager(
                "Premier Gérant",
                "manager@example.com"
        );

        assertEquals("activation-token", result);

        verify(userRepository).saveAndFlush(argThat(user ->
                user.getRole() == UserRole.GERANT
                        && Boolean.FALSE.equals(user.getActive())
                        && user.getPinHash() == null
        ));

        verify(activationService).createActivationToken(1);
    }

    @Test
    void shouldRejectSetupWhenManagerAlreadyExists() {

        when(userRepository.existsByRole(UserRole.GERANT))
                .thenReturn(true);

        assertThrows(
                IllegalStateException.class,
                () -> setupService.initializeFirstManager(
                        "Autre Gérant",
                        "other@example.com"
                )
        );

        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(activationService);
    }
}
