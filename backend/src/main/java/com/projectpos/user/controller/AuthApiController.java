package com.projectpos.user.controller;

import com.projectpos.user.dto.LoginRequest;
import com.projectpos.user.dto.UserResponse;
import com.projectpos.user.entity.AppUser;
import com.projectpos.user.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auth")
@ConditionalOnWebApplication(
        type = ConditionalOnWebApplication.Type.SERVLET
)
public class AuthApiController {

    private final UserService userService;
    private final SecurityContextRepository securityContextRepository;

    public AuthApiController(
            UserService userService,
            SecurityContextRepository securityContextRepository
    ) {
        this.userService = userService;
        this.securityContextRepository = securityContextRepository;
    }

    @GetMapping("/csrf")
    public CsrfToken getCsrfToken(CsrfToken csrfToken) {
        csrfToken.getToken();
        return csrfToken;
    }

    @PostMapping("/login")
    public UserResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AppUser user;

        try {
            user = userService.authenticate(
                    request.userId(),
                    request.pinCode()
            );
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Identifiants invalides"
            );
        }

        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        user.getId().toString(),
                        null,
                        List.of(
                                new SimpleGrantedAuthority(
                                        "ROLE_" + user.getRole().name()
                                )
                        )
                );

        SecurityContext context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);

        // Renouveler l'identifiant de session
        HttpSession session =
                httpRequest.getSession(true);

        if (!session.isNew()) {
            httpRequest.changeSessionId();
        }

        SecurityContextHolder.setContext(context);

        securityContextRepository.saveContext(
                context,
                httpRequest,
                httpResponse
        );

        // Compatibilité temporaire avec les
        // services métier existants.
        session.setAttribute("currentUser", user);

        return userService.toResponse(user);
    }

    @GetMapping("/me")
    public UserResponse getCurrentUser(
            Authentication authentication
    ) {
        if (authentication == null
                || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Aucun utilisateur connecté"
            );
        }

        Integer userId;

        try {
            userId = Integer.valueOf(
                    authentication.getName()
            );
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Session invalide"
            );
        }

        AppUser user = userService.findAll()
                .stream()
                .filter(candidate ->
                        candidate.getId().equals(userId)
                )
                .filter(candidate ->
                        Boolean.TRUE.equals(
                                candidate.getActive()
                        )
                )
                .findFirst()
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Utilisateur inactif ou introuvable"
                        )
                );

        return userService.toResponse(user);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(
            HttpServletRequest request
    ) {
        HttpSession session =
                request.getSession(false);

        if (session != null) {
            session.invalidate();
        }

        SecurityContextHolder.clearContext();
    }
}
