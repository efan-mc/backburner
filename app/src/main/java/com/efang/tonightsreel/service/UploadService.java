package com.efang.tonightsreel.service;

import com.efang.tonightsreel.core.Export;
import com.efang.tonightsreel.core.ExportReader;
import com.efang.tonightsreel.core.InvalidExportException;
import com.efang.tonightsreel.core.LetterboxdCsv;
import com.efang.tonightsreel.core.MemberFilm;
import com.efang.tonightsreel.dto.UploadResponse;
import com.efang.tonightsreel.exception.MemberNotFoundException;
import com.efang.tonightsreel.repository.FetchQueueRepository;
import com.efang.tonightsreel.repository.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
/*
    Validate zip then write. Designed so a zip is read and checked before
    anything is uploaded
 */
@Service
public class UploadService {

    static final int MAX_SKIPPED_SHOWN = 20;

    private final MemberRepository members;
    private final FetchQueueRepository queue;
    private final TransactionTemplate tx;

    public UploadService(MemberRepository members, FetchQueueRepository queue, TransactionTemplate tx) {
        this.members = members;
        this.queue = queue;
        this.tx = tx;
    }

    public UploadResponse create(InputStream zip) throws IOException, InvalidExportException {
        Export export = ExportReader.read(zip);
        return tx.execute(status -> store(members.create(), export));
    }

    public UploadResponse replace(UUID member, InputStream zip) throws IOException, InvalidExportException {
        if (!members.exists(member)) throw new MemberNotFoundException(member);
        Export export = ExportReader.read(zip);
        return tx.execute(status -> store(member, export));
    }

    private UploadResponse store(UUID member, Export export) {
        members.replaceFilms(member, MemberFilm.fromExport(export));
        int queued = queue.enqueueUnmatched(member);

        List<String> skipped = new ArrayList<>();
        addSkipped(skipped, "watchlist.csv", export.watchlist());
        export.ratings().ifPresent(r -> addSkipped(skipped, "ratings.csv", r));
        export.watched().ifPresent(w -> addSkipped(skipped, "watched.csv", w));

        List<String> missing = new ArrayList<>();
        if (export.ratings().isEmpty()) missing.add("ratings.csv");
        if (export.watched().isEmpty()) missing.add("watched.csv");

        return new UploadResponse(member,
                export.watchlist().entries().size(),
                export.ratings().map(r -> r.entries().size()).orElse(0),
                export.watched().map(w -> w.entries().size()).orElse(0),
                skipped.size(),
                skipped.subList(0, Math.min(skipped.size(), MAX_SKIPPED_SHOWN)),
                missing,
                queued);
    }

    private static void addSkipped(List<String> out, String file, LetterboxdCsv.ParseResult<?> result) {
        result.skipped().forEach(reason -> out.add(file + " " + reason));
    }
}
