package io.github.yagogefaell.asaltamontes.legal;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/legal")
public class LegalController {

    private final LegalService legal;

    /** Public: the version of the terms in force, so the front can tell if the text it shows is outdated. */
    @GetMapping("/versions")
    public Map<String, String> versions() {
        return Map.of("termsVersion", legal.currentVersion());
    }
}
