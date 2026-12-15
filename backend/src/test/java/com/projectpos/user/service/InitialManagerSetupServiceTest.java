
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
import org.mockito.InOrder;

import java.util.List;
import java.util.Optional;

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

    @Test
    void shouldRecoverInvitationForInactiveManagerWithoutPin() {

        AppUser manager = new AppUser();
        manager.setId(1);
        manager.setRole(UserRole.GERANT);
        manager.setActive(false);
        manager.setPinHash(null);

        when(userRepository.findIdsByRole(UserRole.GERANT))
                .thenReturn(List.of(1));

        when(userRepository.findByIdForUpdate(1))
                .thenReturn(Optional.of(manager));

        when(activationService.createActivationToken(1))
                .thenReturn("new-activation-token");

        String token =
                setupService.recoverInitialManagerInvitation();

        assertEquals("new-activation-token", token);

        InOrder inOrder = inOrder(
                userRepository,
                activationService
        );

        inOrder.verify(userRepository)
                .findIdsByRole(UserRole.GERANT);

        inOrder.verify(userRepository)
                .findByIdForUpdate(1);

        inOrder.verify(activationService)
                .createActivationToken(1);
    }

    @Test
    void shouldRejectRecoveryWhenNoManagerExists() {

        when(userRepository.findIdsByRole(UserRole.GERANT))
                .thenReturn(List.of());

        assertThrows(
                IllegalStateException.class,
                () -> setupService.recoverInitialManagerInvitation()
        );

        verifyNoInteractions(activationService);
    }

    @Test
    void shouldRejectRecoveryWhenMultipleManagersExist() {

        when(userRepository.findIdsByRole(UserRole.GERANT))
                .thenReturn(List.of(1, 2));

        assertThrows(
                IllegalStateException.class,
                () -> setupService.recoverInitialManagerInvitation()
        );

        verifyNoInteractions(activationService);
    }

    @Test
    void shouldRejectRecoveryForActiveManager() {

        AppUser manager = new AppUser();
        manager.setId(1);
        manager.setRole(UserRole.GERANT);
        manager.setActive(true);

        when(userRepository.findIdsByRole(UserRole.GERANT))
                .thenReturn(List.of(1));

        when(userRepository.findByIdForUpdate(1))
                .thenReturn(Optional.of(manager));

        assertThrows(
                IllegalStateException.class,
                () -> setupService.recoverInitialManagerInvitation()
        );

        verifyNoInteractions(activationService);
    }

    @Test
    void shouldRejectRecoveryForInactiveManagerWithPin() {

        AppUser manager = new AppUser();
        manager.setId(1);
        manager.setRole(UserRole.GERANT);
        manager.setActive(false);
        manager.setPinHash("existing-pin-hash");

        when(userRepository.findIdsByRole(UserRole.GERANT))
                .thenReturn(List.of(1));

        when(userRepository.findByIdForUpdate(1))
                .thenReturn(Optional.of(manager));

        assertThrows(
                IllegalStateException.class,
                () -> setupService.recoverInitialManagerInvitation()
        );

        verifyNoInteractions(activationService);
    }

    @Test
    void shouldRejectRecoveryWhenManagerIsNotFound() {

        when(userRepository.findIdsByRole(UserRole.GERANT))
                .thenReturn(List.of(1));

        when(userRepository.findByIdForUpdate(1))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalStateException.class,
                () -> setupService.recoverInitialManagerInvitation()
        );

        verifyNoInteractions(activationService);
    }

    @Test
    void shouldRejectRecoveryWhenManagerRoleHasChanged() {

        AppUser updatedUser = new AppUser();
        updatedUser.setId(1);
        updatedUser.setRole(UserRole.VENDEUR);
        updatedUser.setActive(false);

        when(userRepository.findIdsByRole(UserRole.GERANT))
                .thenReturn(List.of(1));

        when(userRepository.findByIdForUpdate(1))
                .thenReturn(Optional.of(updatedUser));

        assertThrows(
                IllegalStateException.class,
                () -> setupService.recoverInitialManagerInvitation()
        );

        verifyNoInteractions(activationService);
    }
}
