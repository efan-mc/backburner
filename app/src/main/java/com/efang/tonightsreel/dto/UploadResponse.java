package com.efang.tonightsreel.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.UUID;

// editToken only sent on create
public record UploadResponse(UUID memberId,
                             @JsonInclude(JsonInclude.Include.NON_NULL) String editToken,
                             int watchlist, int rated, int watched,
                             int skippedRows, List<String> skipped, List<String> missingFiles,
                             int queued) {
}
