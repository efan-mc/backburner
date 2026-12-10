package com.efang.backburner.core;

import java.text.Normalizer;
import java.util.Locale;

public class TitleNormaliser {

    public static String normalise(String title) {
        String s = Normalizer.normalize(title, Normalizer.Form.NFD);
        s = s.replace("&", "and");
        // Drop accents, then anything that isn't a letter or digit in any script
        return s.trim().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
