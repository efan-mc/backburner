package com.efang.tonightsreel.service;

import com.efang.tonightsreel.core.Export;
import com.efang.tonightsreel.core.ExportReader;
import com.efang.tonightsreel.core.InvalidExportException;
import com.efang.tonightsreel.core.LetterboxdCsv;
import com.efang.tonightsreel.core.MemberFilm;
import com.efang.tonightsreel.dto.UploadResponse;
import com.efang.tonightsreel.exception.MemberNotFoundException;
import com.efang.tonightsreel.exception.UploadsBusyException;
import com.efang.tonightsreel.exception.WrongEditTokenException;
import com.efang.tonightsreel.repository.FetchQueueRepository;
import com.efang.tonightsreel.repository.MemberRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Semaphore;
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
    private final ApplicationEventPublisher events;
    // Caps parses running at once, parsing is the memory heavy part
    private final Semaphore permits;

    public UploadService(MemberRepository members, FetchQueueRepository queue, TransactionTemplate tx,
                         ApplicationEventPublisher events, @Value("${uploads.max-concurrent}") int maxConcurrent) {
        this.members = members;
        this.queue = queue;
        this.tx = tx;
        this.events = events;
        this.permits = new Semaphore(maxConcurrent);
    }

    public UploadResponse create(InputStream zip) throws IOException, InvalidExportException {
        acquire();
        try {
            Export export = ExportReader.read(zip);
            String token = EditTokens.generate();
            UploadResponse response = tx.execute(status -> store(members.create(EditTokens.hash(token)), token, export));
            // After commit, so the worker can see the rows
            events.publishEvent(new FilmsQueued());
            return response;
        } finally {
            permits.release();
        }
    }

    // Token checked before parsing so no token means no work
    public UploadResponse replace(UUID member, String editToken, InputStream zip)
            throws IOException, InvalidExportException {
        byte[] hash = members.editTokenHash(member).orElseThrow(() -> new MemberNotFoundException(member));
        if (!EditTokens.matches(editToken, hash)) throw new WrongEditTokenException();

        acquire();
        try {
            Export export = ExportReader.read(zip);
            UploadResponse response = tx.execute(status -> {
                // Stops two re-uploads colliding on insert
                members.lock(member);
                return store(member, null, export);
            });
            events.publishEvent(new FilmsQueued());
            return response;
        } finally {
            permits.release();
        }
    }

    private void acquire() {
        if (!permits.tryAcquire()) throw new UploadsBusyException();
    }

    private UploadResponse store(UUID member, String editToken, Export export) {
        members.replaceFilms(member, MemberFilm.fromExport(export));
        int queued = queue.enqueueUnmatched(member);

        List<String> skipped = new ArrayList<>();
        addSkipped(skipped, "watchlist.csv", export.watchlist());
        export.ratings().ifPresent(r -> addSkipped(skipped, "ratings.csv", r));
        export.watched().ifPresent(w -> addSkipped(skipped, "watched.csv", w));

        List<String> missing = new ArrayList<>();
        if (export.ratings().isEmpty()) missing.add("ratings.csv");
        if (export.watched().isEmpty()) missing.add("watched.csv");

        return new UploadResponse(member, editToken,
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
