package com.efang.tonightsreel.core;

import java.text.Normalizer;

public class TitleNormaliser {

    public static String normalise(String title) {
        String s = Normalizer.normalize(title, Normalizer.Form.NFD);
        s = s.replace("&", "and");
        return s.trim().toLowerCase().replaceAll("[^a-z0-9]", "");
    }
}
