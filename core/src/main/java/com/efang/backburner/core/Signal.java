package com.efang.backburner.core;

public enum Signal {
    NORMAL,
    COLD_START, // no ratings
    LOW_SIGNAL // ratings exists but not many
}
