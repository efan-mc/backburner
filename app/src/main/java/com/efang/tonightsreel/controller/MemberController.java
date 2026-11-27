package com.efang.tonightsreel.controller;

import com.efang.tonightsreel.core.InvalidExportException;
import com.efang.tonightsreel.dto.JobsResponse;
import com.efang.tonightsreel.dto.SampleResponse;
import com.efang.tonightsreel.dto.UploadResponse;
import com.efang.tonightsreel.service.JobService;
import com.efang.tonightsreel.service.SampleService;
import com.efang.tonightsreel.service.UploadService;
import com.efang.tonightsreel.web.RateLimitedUpload;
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
    private final SampleService sample;

    public MemberController(UploadService uploads, JobService jobs, SampleService sample) {
        this.uploads = uploads;
        this.jobs = jobs;
        this.sample = sample;
    }

    // The "Try a sample watchlist" button
    @PostMapping("/sample")
    public SampleResponse sample() {
        return new SampleResponse(sample.ensure(), true);
    }

    // New member for Letterboxd zip
    @RateLimitedUpload
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> create(@RequestParam("export") MultipartFile export)
        throws IOException, InvalidExportException {
        try (InputStream zip = export.getInputStream()) {
            UploadResponse body = uploads.create(zip);
            return ResponseEntity.created(URI.create("/api/members/" + body.memberId())).body(body);
        }
    }

    // Updating current user info with newer export
    @RateLimitedUpload
    @PutMapping(path = "/{member}/export", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadResponse replace(@PathVariable UUID member,
                                  @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                  @RequestParam("export") MultipartFile export)
        throws IOException, InvalidExportException {
        try (InputStream zip = export.getInputStream()) {
            return uploads.replace(member, BearerTokens.from(authorization), zip);
        }
    }

    // Polled by the page while processing
    @GetMapping("/{member}/jobs")
    public JobsResponse jobs(@PathVariable UUID member) {
        return jobs.progress(member);
    }
}
