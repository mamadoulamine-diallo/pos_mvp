
package com.projectpos.user.service;

import com.projectpos.user.entity.AppUser;
import com.projectpos.user.entity.UserActivationToken;
import com.projectpos.user.repository.UserActivationTokenRepository;
import com.projectpos.user.repository.UserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
public class UserActivationService {

    private final UserRepository userRepository;
    private final UserActivationTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;

    private final SecureRandom secureRandom = new SecureRandom();

    public UserActivationService(
            UserRepository userRepository,
            UserActivationTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
    }


    @Transactional
    public String createActivationToken(Integer userId) {

        AppUser user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Utilisateur introuvable"
                        )
                );

        if (Boolean.TRUE.equals(user.getActive())) {
            throw new IllegalStateException(
                    "Le compte est déjà actif"
            );
        }

        Instant now = Instant.now();

        List<UserActivationToken> previousTokens =
                tokenRepository.findByUserIdAndUsedAtIsNull(userId);

        for (UserActivationToken previousToken : previousTokens) {
            previousToken.setUsedAt(now);
        }

        tokenRepository.saveAll(previousTokens);

        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);

        String rawToken = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        UserActivationToken token = new UserActivationToken();

        token.setUser(user);
        token.setTokenHash(hashToken(rawToken));
        token.setExpiresAt(
                now.plus(24, ChronoUnit.HOURS)
        );

        tokenRepository.save(token);

        return rawToken;
    }


    @Transactional
    public void activateUser(
            String rawToken,
            String pinCode
    ) {
        if (pinCode == null ||
                !pinCode.matches("\\d{4}")) {
            throw new IllegalArgumentException(
                    "Le PIN doit contenir exactement 4 chiffres"
            );
        }

        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException(
                    "Invitation invalide"
            );
        }

        String tokenHash = hashToken(rawToken);

        // 1. Identifier l'utilisateur sans verrouiller le jeton
        Integer userId = tokenRepository
                .findUserIdByTokenHash(tokenHash)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Invitation invalide"
                        )
                );

        // 2. Verrouiller l'utilisateur
        AppUser user = userRepository
                .findByIdForUpdate(userId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Utilisateur introuvable"
                        )
                );

        // 3. Verrouiller le jeton
        UserActivationToken token = tokenRepository
                .findByTokenHash(tokenHash)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Invitation invalide"
                        )
                );

        // 4. Vérifier la cohérence du jeton
        if (!userId.equals(token.getUser().getId())) {
            throw new IllegalArgumentException(
                    "Invitation invalide"
            );
        }

        Instant now = Instant.now();

        // 5. Vérifier la validité du jeton
        if (token.getUsedAt() != null ||
                !token.getExpiresAt().isAfter(now)) {
            throw new IllegalArgumentException(
                    "Invitation expirée ou déjà utilisée"
            );
        }

        // 6. Vérifier l'état du compte
        if (Boolean.TRUE.equals(user.getActive())) {
            throw new IllegalStateException(
                    "Compte déjà actif"
            );
        }

        // 7. Activer le compte
        user.setPinHash(
                passwordEncoder.encode(pinCode)
        );
        user.setActive(true);

        // 8. Consommer le jeton
        token.setUsedAt(now);

        userRepository.save(user);
        tokenRepository.save(token);
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    rawToken.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "SHA-256 indisponible",
                    exception
            );
        }
    }
}
