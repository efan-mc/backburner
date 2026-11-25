package com.efang.tonightsreel.controller;

import com.efang.tonightsreel.core.Mode;
import com.efang.tonightsreel.dto.PicksResponse;
import com.efang.tonightsreel.dto.ProfileResponse;
import com.efang.tonightsreel.service.PicksService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/members/{member}")
public class PicksController {

    // More than any real session would pass on, stops a giant query string
    static final int MAX_EXCLUDES = 500;

    private final PicksService picks;

    public PicksController(PicksService picks) {
        this.picks = picks;
    }

    // exclude carries the "Not tonight"s, so the server keeps no session
    @GetMapping("/picks")
    public PicksResponse picks(@PathVariable UUID member,
                               @RequestParam(defaultValue = "tonight") String mode,
                               @RequestParam(required = false) List<Integer> exclude,
                               @RequestParam(required = false) Integer film) {
        if (exclude != null && exclude.size() > MAX_EXCLUDES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Too many excluded films");
        }
        return picks.picks(member, mode(mode), exclude == null ? new HashSet<>() : new HashSet<>(exclude), film);
    }

    @GetMapping("/profile")
    public ProfileResponse profile(@PathVariable UUID member) {
        return picks.profile(member);
    }

    // "Seen it" changes the list, so it needs the edit token like re-upload does
    @PostMapping("/films/{tmdbId}/seen")
    public ResponseEntity<Void> seen(@PathVariable UUID member, @PathVariable int tmdbId,
                                     @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        picks.markSeen(member, BearerTokens.from(authorization), tmdbId);
        return ResponseEntity.noContent().build();
    }

    private static Mode mode(String value) {
        try {
            return Mode.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "mode must be tonight or backlog");
        }
    }
}