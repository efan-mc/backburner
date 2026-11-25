package com.efang.tonightsreel.dto;

import java.util.List;

// TMDB progress for one member's films. done once nothing is pending, posters fill the grid while it runs
public record JobsResponse(int total, int matched, int failed, int pending, boolean done, List<String> posters) {
}
