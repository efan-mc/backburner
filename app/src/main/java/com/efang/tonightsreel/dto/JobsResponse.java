package com.efang.tonightsreel.dto;

public record JobsResponse(int total, int matched, int failed, int pending, boolean done) {
}
