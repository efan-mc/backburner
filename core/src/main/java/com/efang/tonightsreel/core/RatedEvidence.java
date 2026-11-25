package com.efang.tonightsreel.core;

import java.util.List;

// A film rated that backs up a pick chosen
public record RatedEvidence(int tmdbId, double rating, List<String> sharedTags) {
}
