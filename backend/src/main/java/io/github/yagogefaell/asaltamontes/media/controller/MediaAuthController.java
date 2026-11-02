package io.github.yagogefaell.asaltamontes.media.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.media.service.MediaUrlSigner;
import lombok.RequiredArgsConstructor;

/**
 * Target of nginx's {@code auth_request} for private images (T23d). Only nginx calls it (nginx does not proxy
 * {@code /internal/} from outside); it answers 204 if the signed URL in {@code X-Original-URI} is valid and 403
 * otherwise. No database access.
 */
@RestController
@RequiredArgsConstructor
public class MediaAuthController {

    private final MediaUrlSigner signer;

    @GetMapping("/internal/media-auth")
    public ResponseEntity<Void> check(@RequestHeader(value = "X-Original-URI", required = false) String originalUri) {
        return (signer.verify(originalUri) ? ResponseEntity.noContent() : ResponseEntity.status(403))
                .cacheControl(CacheControl.noStore()).build();
    }
}
