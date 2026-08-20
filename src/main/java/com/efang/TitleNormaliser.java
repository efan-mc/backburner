package com.efang;

public class TitleNormaliser {

    public static String normalise(String title) {
        return title.trim().toLowerCase().replaceAll("\\s+", " ");
    }
}
