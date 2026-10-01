package com.efang;

public enum MatchRule {
    EXACT, // normalised title equal, year equal
    YEAR_OFF_BY_ONE, // normalised title equal, year +- 1
    ORIGINAL_TITLE, // normalised original_title equal, year +- 1
    FAILED // nothing matched
}
