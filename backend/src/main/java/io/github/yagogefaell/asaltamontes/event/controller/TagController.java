package io.github.yagogefaell.asaltamontes.event.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.event.dto.TagDto;
import io.github.yagogefaell.asaltamontes.event.service.TagService;
import lombok.RequiredArgsConstructor;

/** T84: the tags she can choose for an event and filter the search by, in the order of the chips. */
@RestController
@RequestMapping("/api/event-tags")
@RequiredArgsConstructor
public class TagController {

    private final TagService service;

    @GetMapping
    public List<TagDto> active() {
        return service.active();
    }
}
