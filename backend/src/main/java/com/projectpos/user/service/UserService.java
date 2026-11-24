package com.projectpos.user.service;

import com.projectpos.user.dto.UserResponse;
import com.projectpos.user.entity.AppUser;
import com.projectpos.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import com.projectpos.user.dto.CreateUserRequest;
import com.projectpos.user.dto.UpdateUserRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

@Service
public class UserService {

    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository repository,
            PasswordEncoder passwordEncoder
    ) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }


    public AppUser authenticate(
            Integer userId,
            String pinCode
    ) {
        AppUser user = repository.findById(userId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Identifiants invalides"
                        )
                );

        if (!Boolean.TRUE.equals(user.getActive())) {
            throw new IllegalArgumentException(
                    "Identifiants invalides"
            );
        }

        String pinHash = user.getPinHash();

        if (pinHash == null ||
                !passwordEncoder.matches(pinCode, pinHash)) {
            throw new IllegalArgumentException(
                    "Identifiants invalides"
            );
        }

        return user;
    }


    public List<AppUser> findAll() {
        return repository.findAll();
    }


    public AppUser createUser(CreateUserRequest request) {

        AppUser user = new AppUser();

        user.setFullName(request.fullName());
        user.setEmail(request.email());
        user.setRole(request.role());

        user.setActive(false);
        user.setPinHash(null);

        return repository.save(user);
    }

    public AppUser updateUser(
            Integer id,
            UpdateUserRequest request
    ) {
        AppUser user = repository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Utilisateur introuvable"
                        )
                );

        user.setFullName(request.fullName());
        user.setEmail(request.email());
        user.setRole(request.role());
        user.setActive(request.active());

        return repository.save(user);
    }


    public UserResponse toResponse(AppUser user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getActive()
        );
    }
}