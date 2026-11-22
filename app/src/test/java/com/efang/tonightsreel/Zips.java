package com.efang.tonightsreel;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

// Builds export zips in memory for tests
public class Zips {

    public static final String WATCHLIST_HEADER = "Date,Name,Year,Letterboxd URI\n";
    public static final String RATINGS_HEADER = "Date,Name,Year,Letterboxd URI,Rating\n";

    private Zips() {}

    public static byte[] of(String ... namesAndContents) {
        Map<String, String> files = new LinkedHashMap<>();
        for (int i =0; i < namesAndContents.length; i+=2) files.put(namesAndContents[i], namesAndContents[i+1]);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (var file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }
}
