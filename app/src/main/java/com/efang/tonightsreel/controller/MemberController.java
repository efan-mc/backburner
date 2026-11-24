package com.efang.tonightsreel.controller;

import com.efang.tonightsreel.core.InvalidExportException;
import com.efang.tonightsreel.dto.JobsResponse;
import com.efang.tonightsreel.dto.UploadResponse;
import com.efang.tonightsreel.service.JobService;
import com.efang.tonightsreel.service.UploadService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/members")
public class MemberController {

    private final UploadService uploads;
    private final JobService jobs;

    public MemberController(UploadService uploads, JobService jobs) {
        this.uploads = uploads;
        this.jobs = jobs;
    }

    // New member for Letterboxd zip
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> create(@RequestParam("export") MultipartFile export)
        throws IOException, InvalidExportException {
        try (InputStream zip = export.getInputStream()) {
            UploadResponse body = uploads.create(zip);
            return ResponseEntity.created(URI.create("/api/members/" + body.memberId())).body(body);
        }
    }

    // Updating current user info with newer export
    @PutMapping(path = "/{member}/export", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadResponse replace(@PathVariable UUID member,
                                  @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                  @RequestParam("export") MultipartFile export)
        throws IOException, InvalidExportException {
        try (InputStream zip = export.getInputStream()) {
            return uploads.replace(member, bearerToken(authorization), zip);
        }
    }

    // Polled by the page while processing
    @GetMapping("/{member}/jobs")
    public JobsResponse jobs(@PathVariable UUID member) {
        return jobs.progress(member);
    }

    // "Bearer <token>" to token, anything else is no token
    private static String bearerToken(String authorization) {
        return authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring("Bearer ".length())
                : null;
    }
}
