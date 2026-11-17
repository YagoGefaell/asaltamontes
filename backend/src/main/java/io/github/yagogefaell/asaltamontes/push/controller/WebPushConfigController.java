package io.github.yagogefaell.asaltamontes.push.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.push.dto.WebPushConfigDto;
import io.github.yagogefaell.asaltamontes.push.sender.WebPushSender;
import lombok.RequiredArgsConstructor;

/** The public VAPID key for the PWA to subscribe with (T42c). Authenticated like the rest of {@code /api}. */
@RestController
@RequestMapping("/api/push/web-config")
@RequiredArgsConstructor
public class WebPushConfigController {

    private final WebPushSender sender;

    @GetMapping
    public WebPushConfigDto config() {
        return new WebPushConfigDto(sender.isEnabled(), sender.publicKey());
    }
}
