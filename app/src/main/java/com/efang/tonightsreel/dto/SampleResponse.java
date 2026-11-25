package com.efang.tonightsreel.dto;

import java.util.UUID;

// sample tells the page "Seen it" stays local, there's no edit token for it
public record SampleResponse(UUID memberId, boolean sample) {}
