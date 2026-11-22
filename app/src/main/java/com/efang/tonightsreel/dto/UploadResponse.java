package com.efang.tonightsreel.dto;

import java.util.List;
import java.util.UUID;

public record UploadResponse(UUID memberId, int watchlist, int rated, int watched,
                             int skippedRows, List<String> skipped, List<String> missingFiles,
                             int queued) {
}
