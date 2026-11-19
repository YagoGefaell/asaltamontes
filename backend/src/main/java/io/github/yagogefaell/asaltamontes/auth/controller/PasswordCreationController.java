package io.github.yagogefaell.asaltamontes.auth.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.auth.dto.CreatePasswordRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleReauthStartDto;
import io.github.yagogefaell.asaltamontes.auth.service.PasswordCreationService;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtUtil;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.jsonwebtoken.Claims;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** T24g: a Google-only account creates a password (Ajustes → Seguridad → Crear contraseña). */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/users/me/password")
public class PasswordCreationController {

    private final PasswordCreationService service;
    private final JwtUtil jwtUtil;

    /** First step: the Google URL to confirm it is her (T24e flow). 409 if she already has a password. */
    @PostMapping("/google-reauth")
    public GoogleReauthStartDto startGoogleReauth(@AuthenticationPrincipal UserAccount currentUser) {
        return service.startGoogleReauth(currentUser);
    }

    /**
     * Creates the password with the code Google gave back. 204; her other sessions are closed and this one stays.
     * 403 if the confirmation with Google fails, 409 if she already has a password.
     */
    @PostMapping
    public ResponseEntity<Void> create(@AuthenticationPrincipal UserAccount currentUser,
                                       @Valid @RequestBody CreatePasswordRequest request,
                                       @CookieValue(name = "refreshToken", required = false) String refreshToken) {
        service.create(currentUser, request, ownSessionId(refreshToken, currentUser));
        return ResponseEntity.noContent().build();
    }

    /** The session sending the request, only if its refresh token is valid and hers; otherwise none is kept. */
    private String ownSessionId(String refreshToken, UserAccount currentUser) {
        if (refreshToken == null) {
            return null;
        }
        try {
            Claims claims = jwtUtil.extractAllClaims(refreshToken);
            return jwtUtil.isType(claims, JwtUtil.REFRESH_TYPE) && currentUser.getId().toString().equals(claims.getSubject())
                    ? claims.getId() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
