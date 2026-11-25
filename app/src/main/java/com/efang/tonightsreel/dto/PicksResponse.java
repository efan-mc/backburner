package com.efang.tonightsreel.dto;

import com.efang.tonightsreel.core.Signal;

import java.util.List;

public record PicksResponse(String mode, Signal signal, List<CardResponse> cards) {
}
