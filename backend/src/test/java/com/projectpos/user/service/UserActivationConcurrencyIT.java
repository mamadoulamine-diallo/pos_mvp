package com.projectpos.user.service;

import com.projectpos.user.entity.AppUser;
import com.projectpos.user.entity.UserRole;
import com.projectpos.user.repository.UserRepository;
import com.projectpos.user.repository.UserActivationTokenRepository;

import com.projectpos.user.entity.UserActivationToken;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.RepeatedTest;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE
)
@ActiveProfiles("integration-test")
class UserActivationConcurrencyIT {

    @Autowired
    private UserActivationService activationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserActivationTokenRepository tokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private InitialManagerSetupService setupService;

    @BeforeEach
    void verifyTestDatabase() {

        String databaseName = jdbcTemplate.queryForObject(
                "SELECT DATABASE()",
                String.class
        );

        assertEquals(
                "project_pos_integration_test",
                databaseName,
                "Les tests doivent utiliser la base dédiée"
        );
    }

    private AppUser createInactiveUser() {

        AppUser user = new AppUser();

        user.setFullName("Integration Test User");
        user.setEmail(
                UUID.randomUUID() + "@example.com"
        );
        user.setRole(UserRole.VENDEUR);
        user.setActive(false);
        user.setPinHash(null);

        return userRepository.saveAndFlush(user);
    }

    private boolean attemptActivation(
            String rawToken,
            String pinCode,
            CountDownLatch readyLatch,
            CountDownLatch startLatch
    ) throws InterruptedException {

        readyLatch.countDown();

        if (!startLatch.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException(
                    "Délai de synchronisation dépassé"
            );
        }

        try {
            activationService.activateUser(rawToken, pinCode);
            return true;

        } catch (IllegalArgumentException exception) {

            if ("Invitation expirée ou déjà utilisée"
                    .equals(exception.getMessage())) {
                return false;
            }

            throw exception;
        }
    }

    private String attemptTokenGeneration(
            Integer userId,
            CountDownLatch readyLatch,
            CountDownLatch startLatch
    ) throws InterruptedException {

        readyLatch.countDown();

        if (!startLatch.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException(
                    "Délai de synchronisation dépassé"
            );
        }

        return activationService.createActivationToken(userId);
    }

    private String attemptTokenRenewal(
            Integer userId,
            CountDownLatch readyLatch,
            CountDownLatch startLatch
    ) throws InterruptedException {

        try {

            return attemptTokenGeneration(
                    userId,
                    readyLatch,
                    startLatch
            );

        } catch (IllegalStateException exception) {

            if (!"Le compte est déjà actif"
                    .equals(exception.getMessage())) {

                throw exception;
            }

            AppUser user = userRepository
                    .findById(userId)
                    .orElseThrow();

            assertTrue(
                    Boolean.TRUE.equals(user.getActive()),
                    "Le renouvellement doit être refusé "
                            + "uniquement si le compte est actif"
            );

            return null;
        }
    }

    @Test
    void shouldActivateUserWithRealDatabase() {

        AppUser user = createInactiveUser();

        Integer userId = user.getId();

        // 1. Générer une invitation
        String rawToken =
                activationService.createActivationToken(userId);

        assertNotNull(rawToken);
        assertFalse(rawToken.isBlank());

        // 2. Activer le compte
        activationService.activateUser(rawToken, "4829");

        // 3. Relire le compte depuis MySQL
        AppUser activatedUser = userRepository
                .findById(userId)
                .orElseThrow();

        // 4. Vérifier l'état réellement persisté
        assertTrue(activatedUser.getActive());

        assertNotNull(activatedUser.getPinHash());

        assertTrue(
                passwordEncoder.matches(
                        "4829",
                        activatedUser.getPinHash()
                )
        );

        assertNotEquals(
                "4829",
                activatedUser.getPinHash()
        );

        // 5. Vérifier qu'aucune invitation inutilisée ne reste
        assertTrue(
                tokenRepository
                        .findAllByUserIdAndUsedAtIsNull(userId)
                        .isEmpty()
        );

        // 6. Vérifier que le jeton ne peut pas être réutilisé
        assertThrows(
                IllegalArgumentException.class,
                () -> activationService.activateUser(
                        rawToken, "1234"
                )
        );

        // 7. Vérifier que le PIN initial reste inchangé
        AppUser unchangedUser = userRepository
                .findById(userId)
                .orElseThrow();

        assertTrue(
                passwordEncoder.matches(
                        "4829",
                        unchangedUser.getPinHash()
                )
        );
    }

    @Test
    void shouldAllowOnlyOneConcurrentActivation()
            throws Exception {

        AppUser user = createInactiveUser();

        Integer userId = user.getId();

        String rawToken =
                activationService.createActivationToken(userId);

        String firstPin = "4829";
        String secondPin = "7351";

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch readyLatch =
                new CountDownLatch(2);

        CountDownLatch startLatch =
                new CountDownLatch(1);

        try {

            // 1. Préparer les deux tâches concurrentes

            Future<Boolean> firstResult = executor.submit(
                    () -> attemptActivation(
                            rawToken,
                            firstPin,
                            readyLatch,
                            startLatch
                    )
            );

            Future<Boolean> secondResult = executor.submit(
                    () -> attemptActivation(
                            rawToken,
                            secondPin,
                            readyLatch,
                            startLatch
                    )
            );

            // 2. Attendre que les deux threads soient prêts

            assertTrue(
                    readyLatch.await(10, TimeUnit.SECONDS),
                    "Les deux threads doivent être prêts"
            );

            // 3. Libérer simultanément les deux threads

            startLatch.countDown();

            // 4. Récupérer les résultats

            boolean firstSuccess =
                    firstResult.get(30, TimeUnit.SECONDS);

            boolean secondSuccess =
                    secondResult.get(30, TimeUnit.SECONDS);

            // 5. Une seule activation doit réussir

            int successfulActivations =
                    (firstSuccess ? 1 : 0)
                            + (secondSuccess ? 1 : 0);

            assertEquals(
                    1,
                    successfulActivations,
                    "Une seule activation doit réussir"
            );

            // 6. Relire l'état réellement persisté

            AppUser activatedUser = userRepository
                    .findById(userId)
                    .orElseThrow();

            assertTrue(activatedUser.getActive());
            assertNotNull(activatedUser.getPinHash());

            // 7. Identifier le PIN gagnant

            String winningPin =
                    firstSuccess ? firstPin : secondPin;

            String losingPin =
                    firstSuccess ? secondPin : firstPin;

            // 8. Vérifier que seul le PIN gagnant est valide

            assertTrue(
                    passwordEncoder.matches(
                            winningPin,
                            activatedUser.getPinHash()
                    )
            );

            assertFalse(
                    passwordEncoder.matches(
                            losingPin,
                            activatedUser.getPinHash()
                    )
            );

            // 9. Vérifier que l'invitation est consommée

            assertTrue(
                    tokenRepository
                            .findAllByUserIdAndUsedAtIsNull(userId)
                            .isEmpty()
            );

        } finally {

            startLatch.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30, TimeUnit.SECONDS
                    ),
                    "Les threads doivent être terminés"
            );
        }
    }

    @Test
    void shouldKeepOnlyOneUsableTokenAfterConcurrentGeneration()
            throws Exception {

        AppUser user = createInactiveUser();

        Integer userId = user.getId();

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch readyLatch =
                new CountDownLatch(2);

        CountDownLatch startLatch =
                new CountDownLatch(1);

        try {

            // 1. Préparer les deux générations

            Future<String> firstResult = executor.submit(
                    () -> attemptTokenGeneration(
                            userId,
                            readyLatch,
                            startLatch
                    )
            );

            Future<String> secondResult = executor.submit(
                    () -> attemptTokenGeneration(
                            userId,
                            readyLatch,
                            startLatch
                    )
            );

            // 2. Attendre les deux threads

            assertTrue(
                    readyLatch.await(10, TimeUnit.SECONDS),
                    "Les deux threads doivent être prêts"
            );

            // 3. Autoriser leur exécution

            startLatch.countDown();

            // 4. Récupérer les deux jetons

            String firstToken =
                    firstResult.get(30, TimeUnit.SECONDS);

            String secondToken =
                    secondResult.get(30, TimeUnit.SECONDS);

            assertNotNull(firstToken);
            assertNotNull(secondToken);

            assertFalse(firstToken.isBlank());
            assertFalse(secondToken.isBlank());

            assertNotEquals(firstToken, secondToken);

            // 5. Rechercher les invitations non consommées

            List<UserActivationToken> remainingTokens =
                    tokenRepository
                            .findAllByUserIdAndUsedAtIsNull(userId);

            assertEquals(
                    1,
                    remainingTokens.size(),
                    "Une seule invitation doit rester utilisable"
            );

            UserActivationToken remainingToken =
                    remainingTokens.getFirst();

            assertTrue(
                    remainingToken.getExpiresAt()
                            .isAfter(Instant.now())
            );

            // 6. Identifier le jeton encore utilisable

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            String firstTokenHash = HexFormat.of().formatHex(
                    digest.digest(
                            firstToken.getBytes(
                                    StandardCharsets.UTF_8
                            )
                    )
            );

            String secondTokenHash = HexFormat.of().formatHex(
                    digest.digest(
                            secondToken.getBytes(
                                    StandardCharsets.UTF_8
                            )
                    )
            );

            String remainingHash =
                    remainingToken.getTokenHash();

            assertTrue(
                    remainingHash.equals(firstTokenHash)
                            || remainingHash.equals(secondTokenHash)
            );

            boolean firstTokenIsUsable =
                    remainingHash.equals(firstTokenHash);

            String validToken =
                    firstTokenIsUsable
                            ? firstToken
                            : secondToken;

            String invalidatedToken =
                    firstTokenIsUsable
                            ? secondToken
                            : firstToken;

            // 7. Vérifier que l'ancien jeton est refusé

            IllegalArgumentException exception = assertThrows(
                    IllegalArgumentException.class,
                    () -> activationService.activateUser(
                            invalidatedToken, "7351"
                    )
            );

            assertEquals(
                    "Invitation expirée ou déjà utilisée",
                    exception.getMessage()
            );

            // 8. Vérifier que le compte est toujours inactif

            AppUser inactiveUser = userRepository
                    .findById(userId)
                    .orElseThrow();

            assertFalse(inactiveUser.getActive());
            assertNull(inactiveUser.getPinHash());

            // 9. Activer le compte avec le jeton valide

            activationService.activateUser(validToken, "4829");

            // 10. Vérifier l'état final

            AppUser activatedUser = userRepository
                    .findById(userId)
                    .orElseThrow();

            assertTrue(activatedUser.getActive());

            assertTrue(
                    passwordEncoder.matches(
                            "4829",
                            activatedUser.getPinHash()
                    )
            );

            assertTrue(
                    tokenRepository
                            .findAllByUserIdAndUsedAtIsNull(userId)
                            .isEmpty()
            );

        } finally {

            startLatch.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30, TimeUnit.SECONDS
                    ),
                    "Les threads doivent être terminés"
            );
        }
    }

    @Test
    void shouldHandleConcurrentActivationAndTokenRenewal()
            throws Exception {

        AppUser user = createInactiveUser();

        Integer userId = user.getId();

        String originalToken =
                activationService.createActivationToken(userId);

        String activationPin = "4829";

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch readyLatch =
                new CountDownLatch(2);

        CountDownLatch startLatch =
                new CountDownLatch(1);

        try {

            // 1. Préparer la tentative d'activation

            Future<Boolean> activationResult = executor.submit(
                    () -> attemptActivation(
                            originalToken,
                            activationPin,
                            readyLatch,
                            startLatch
                    )
            );

            // 2. Préparer le renouvellement

            Future<String> renewalResult = executor.submit(
                    () -> attemptTokenRenewal(
                            userId,
                            readyLatch,
                            startLatch
                    )
            );

            // 3. Synchroniser le départ

            assertTrue(
                    readyLatch.await(10, TimeUnit.SECONDS),
                    "Les deux threads doivent être prêts"
            );

            startLatch.countDown();

            // 4. Récupérer les résultats

            boolean activationSucceeded =
                    activationResult.get(30, TimeUnit.SECONDS);

            String renewedToken =
                    renewalResult.get(30, TimeUnit.SECONDS);

            boolean renewalSucceeded =
                    renewedToken != null;

            // 5. Une seule opération doit réussir

            assertNotEquals(
                    activationSucceeded,
                    renewalSucceeded,
                    "Une seule opération doit réussir"
            );

            // 6. Relire l'état persisté

            AppUser persistedUser = userRepository
                    .findById(userId)
                    .orElseThrow();

            List<UserActivationToken> remainingTokens =
                    tokenRepository
                            .findAllByUserIdAndUsedAtIsNull(userId);

            if (activationSucceeded) {

                // SCENARIO A : l'activation gagne

                assertTrue(persistedUser.getActive());

                assertNotNull(persistedUser.getPinHash());

                assertTrue(
                        passwordEncoder.matches(
                                activationPin,
                                persistedUser.getPinHash()
                        )
                );

                assertNull(renewedToken);

                assertTrue(remainingTokens.isEmpty());

            } else {

                // SCENARIO B : le renouvellement gagne

                assertFalse(persistedUser.getActive());

                assertNull(persistedUser.getPinHash());

                assertNotNull(renewedToken);

                assertFalse(renewedToken.isBlank());

                assertNotEquals(originalToken, renewedToken);

                assertEquals(1, remainingTokens.size());

                assertTrue(
                        remainingTokens.getFirst()
                                .getExpiresAt()
                                .isAfter(Instant.now())
                );

                // L'ancienne invitation doit être refusée

                assertThrows(
                        IllegalArgumentException.class,
                        () -> activationService.activateUser(
                                originalToken, "7351"
                        )
                );

                // La nouvelle invitation doit fonctionner

                activationService.activateUser(
                        renewedToken, activationPin
                );

                AppUser activatedUser = userRepository
                        .findById(userId)
                        .orElseThrow();

                assertTrue(activatedUser.getActive());

                assertTrue(
                        passwordEncoder.matches(
                                activationPin,
                                activatedUser.getPinHash()
                        )
                );

                assertTrue(
                        tokenRepository
                                .findAllByUserIdAndUsedAtIsNull(userId)
                                .isEmpty()
                );
            }

        } finally {

            startLatch.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30, TimeUnit.SECONDS
                    ),
                    "Les threads doivent être terminés"
            );
        }
    }

    @RepeatedTest(3)
    void shouldRecoverInitialManagerInvitationWithRealDatabase() {

        // 1. Vérifier les préconditions

        assertTrue(
                userRepository.findIdsByRole(UserRole.GERANT)
                        .isEmpty(),
                "La base de test ne doit contenir aucun gérant"
        );

        Integer managerId = null;

        try {

            // 2. Initialiser le premier gérant

            String originalToken =
                    setupService.initializeFirstManager(
                            "Integration Test Manager",
                            UUID.randomUUID() + "@example.com"
                    );

            List<Integer> managerIds =
                    userRepository.findIdsByRole(UserRole.GERANT);

            assertEquals(1, managerIds.size());

            managerId = managerIds.getFirst();

            // 3. Récupérer une nouvelle invitation

            String recoveredToken =
                    setupService.recoverInitialManagerInvitation();

            assertNotNull(recoveredToken);
            assertFalse(recoveredToken.isBlank());
            assertNotEquals(originalToken, recoveredToken);

            // 4. Vérifier qu'un seul gérant existe toujours

            assertEquals(
                    List.of(managerId),
                    userRepository.findIdsByRole(UserRole.GERANT)
            );

            AppUser manager = userRepository
                    .findById(managerId)
                    .orElseThrow();

            assertFalse(manager.getActive());
            assertNull(manager.getPinHash());

            // 5. Vérifier les invitations

            assertEquals(
                    1,
                    tokenRepository
                            .findAllByUserIdAndUsedAtIsNull(managerId)
                            .size()
            );

            // 6. L'ancienne invitation doit être refusée

            assertThrows(
                    IllegalArgumentException.class,
                    () -> activationService.activateUser(
                            originalToken, "7351"
                    )
            );

            // 7. Activer le gérant avec la nouvelle invitation

            activationService.activateUser(
                    recoveredToken, "4829"
            );

            AppUser activatedManager = userRepository
                    .findById(managerId)
                    .orElseThrow();

            assertTrue(activatedManager.getActive());

            assertTrue(
                    passwordEncoder.matches(
                            "4829",
                            activatedManager.getPinHash()
                    )
            );

            // 8. Refuser toute nouvelle récupération

            assertThrows(
                    IllegalStateException.class,
                    () -> setupService
                            .recoverInitialManagerInvitation()
            );

            assertTrue(
                    tokenRepository
                            .findAllByUserIdAndUsedAtIsNull(managerId)
                            .isEmpty()
            );

        } finally {

            // 9. Nettoyer les données créées par ce test

            if (managerId != null) {

                jdbcTemplate.update(
                        """
                        DELETE FROM user_activation_token
                        WHERE user_id = ?
                        """,
                        managerId
                );

                userRepository.deleteById(managerId);
            }
        }
    }
}