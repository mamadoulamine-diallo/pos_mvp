
package com.projectpos.user.bootstrap;

import com.projectpos.user.service.InitialManagerSetupService;

import com.projectpos.shared.persistence.MySqlNamedLock;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.Console;

@Component
@Profile("bootstrap")
@EnableConfigurationProperties(BootstrapProperties.class)
public class InitialManagerBootstrapRunner
        implements ApplicationRunner {

    private final InitialManagerSetupService setupService;
    private final BootstrapProperties properties;
    private final MySqlNamedLock namedLock;

    public InitialManagerBootstrapRunner(
            InitialManagerSetupService setupService,
            BootstrapProperties properties,
            MySqlNamedLock namedLock
    ) {
        this.setupService = setupService;
        this.properties = properties;
        this.namedLock = namedLock;
    }

    @Override
    public void run(ApplicationArguments args) {

        Console console = System.console();

        if (console == null) {
            throw new IllegalStateException(
                    "Le bootstrap nécessite une console interactive"
            );
        }

        String token = switch (properties.action()) {

            case "initialize" -> initialize();

            case "recover" -> namedLock.execute(
                    "initial_manager",
                    10,
                    setupService::recoverInitialManagerInvitation
            );

            default -> throw new IllegalArgumentException(
                    "Action bootstrap inconnue"
            );
        };

        console.printf(
                "%nInvitation du premier gérant disponible.%n"
        );

        console.printf(
                "Jeton d'activation : %s%n", token
        );

        console.printf(
                "Ce jeton est valable 24 heures.%n"
        );

        console.flush();
    }


    private String initialize() {

        if (properties.fullName() == null
                || properties.fullName().isBlank()) {
            throw new IllegalArgumentException(
                    "Le nom du premier gérant est obligatoire"
            );
        }

        if (properties.email() == null
                || properties.email().isBlank()) {
            throw new IllegalArgumentException(
                    "L'adresse email du premier gérant est obligatoire"
            );
        }

        return namedLock.execute(
                "initial_manager",
                10,
                () -> setupService.initializeFirstManager(
                        properties.fullName().trim(),
                        properties.email().trim()
                )
        );
    }


}
