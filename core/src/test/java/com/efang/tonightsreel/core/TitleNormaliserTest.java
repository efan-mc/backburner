package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for different stages of the title normaliser class.
 * Each increasing in complexity as the function changes
 */
class TitleNormaliserTest {

    // 1st Iteration
    @Test
    void collapsesWhitespaceAndLowercases() {
        assertEquals("thegreenmile", TitleNormaliser.normalise("    The   Green Mile"));
    }

    // 2nd Iteration
    @Test
    void stripsToAlphanumericOnly() {
        assertEquals("thegreenmile", TitleNormaliser.normalise("    The   Green Mile"));
    }

    // 3rd Iteration
    @Test
    void parsesAccents() {
        assertEquals("lesamourai", TitleNormaliser.normalise("Le Samouraï"));
    }

    // 4th Iteration
    @Test
    void convertsFancyAndToAnd() {
        assertEquals("oliverandcompany", TitleNormaliser.normalise("Oliver & Company"));
    }

}
