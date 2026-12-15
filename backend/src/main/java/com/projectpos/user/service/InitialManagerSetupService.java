
package com.projectpos.user.service;

import com.projectpos.user.entity.AppUser;
import com.projectpos.user.entity.UserRole;
import com.projectpos.user.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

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


    @Transactional
    public String recoverInitialManagerInvitation() {

        List<Integer> managerIds =
                userRepository.findIdsByRole(UserRole.GERANT);

        if (managerIds.size() != 1) {

            throw new IllegalStateException(
                    "La récupération nécessite un seul gérant"
            );
        }

        AppUser manager = userRepository
                .findByIdForUpdate(managerIds.getFirst())
                .orElseThrow(() -> new IllegalStateException(
                        "Le gérant est introuvable"
                ));

        if (manager.getRole() != UserRole.GERANT
                || Boolean.TRUE.equals(manager.getActive())
                || manager.getPinHash() != null) {

            throw new IllegalStateException(
                    "Ce compte ne permet pas la récupération "
                            + "d'une invitation initiale"
            );
        }

        return activationService.createActivationToken(
                manager.getId()
        );
    }

}
