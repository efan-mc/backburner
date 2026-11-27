package com.efang.backburner.core;

import java.util.List;

// A film rated that backs up a pick chosen
public record RatedEvidence(int tmdbId, double rating, List<String> sharedTags) {
}
