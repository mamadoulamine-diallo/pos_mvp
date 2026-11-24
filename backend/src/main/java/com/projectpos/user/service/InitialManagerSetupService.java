
package com.projectpos.user.service;

import com.projectpos.user.entity.AppUser;
import com.projectpos.user.entity.UserRole;
import com.projectpos.user.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InitialManagerSetupService {

    private final UserRepository userRepository;
    private final UserActivationService activationService;

    public InitialManagerSetupService(
            UserRepository userRepository,
            UserActivationService activationService
    ) {
        this.userRepository = userRepository;
        this.activationService = activationService;
    }

    @Transactional
    public String initializeFirstManager(
            String fullName,
            String email
    ) {
        if (userRepository.existsByRole(UserRole.GERANT)) {
            throw new IllegalStateException(
                    "Un gérant existe déjà"
            );
        }

        AppUser manager = new AppUser();
        manager.setFullName(fullName);
        manager.setEmail(email);
        manager.setRole(UserRole.GERANT);
        manager.setActive(false);
        manager.setPinHash(null);

        manager = userRepository.saveAndFlush(manager);

        return activationService.createActivationToken(
                manager.getId()
        );
    }
}
