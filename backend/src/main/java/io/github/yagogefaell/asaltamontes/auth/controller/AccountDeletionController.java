package io.github.yagogefaell.asaltamontes.auth.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.auth.dto.AccountDeletionDto;
import io.github.yagogefaell.asaltamontes.auth.dto.DeleteAccountRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleReauthStartDto;
import io.github.yagogefaell.asaltamontes.auth.service.AccountDeletionService;
import io.github.yagogefaell.asaltamontes.common.cookies.CookieProperties;
import io.github.yagogefaell.asaltamontes.common.cookies.CookieUtil;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/users/me/deletion")
public class AccountDeletionController {

    private final AccountDeletionService deletionService;
    private final CookieProperties cookieProperties;

    /**
     * Asks to delete the caller's account. 202: it is deactivated and hidden now and deleted for good on {@code scheduledFor};
     * logging in before then cancels it. Her sessions are revoked, so the answer also clears the refresh cookie.
     */
    @PostMapping
    public ResponseEntity<AccountDeletionDto> request(@AuthenticationPrincipal UserAccount currentUser,
                                                      @Valid @RequestBody DeleteAccountRequest request) {
        AccountDeletionDto result = deletionService.request(currentUser, request);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .header(HttpHeaders.SET_COOKIE, CookieUtil.clear("refreshToken", "/", cookieProperties).toString())
                .body(result);
    }

    /**
     * First step for accounts without a password (T24e): the Google URL to confirm with a fresh login, with a one-use nonce for
     * her, and the {@code state} the browser keeps. 409 if she has a password (she confirms with it) or the flow is not configured.
     */
    @PostMapping("/google-reauth")
    public GoogleReauthStartDto startGoogleReauth(@AuthenticationPrincipal UserAccount currentUser) {
        return deletionService.startGoogleReauth(currentUser);
    }
}
