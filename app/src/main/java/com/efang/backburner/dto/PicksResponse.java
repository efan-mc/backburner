package com.efang.backburner.dto;

import com.efang.backburner.core.Signal;

import java.util.List;

public record PicksResponse(String mode, Signal signal, List<CardResponse> cards) {
}
