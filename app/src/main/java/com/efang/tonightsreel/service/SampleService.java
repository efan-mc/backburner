package com.efang.tonightsreel.service;

import com.efang.tonightsreel.core.Export;
import com.efang.tonightsreel.core.ExportReader;
import com.efang.tonightsreel.core.InvalidExportException;
import com.efang.tonightsreel.core.MemberFilm;
import com.efang.tonightsreel.exception.SampleDisabledException;
import com.efang.tonightsreel.repository.FetchQueueRepository;
import com.efang.tonightsreel.repository.MemberRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/*
    "Try a sample watchlist": one shared member built from a fake export on the classpath,
    so someone without a Letterboxd account can still see the app work. Fixed id, never purged
 */
@Service
public class SampleService {

    static final String FIXTURE = "sample/sample-export.zip";

    private static final Logger log = LoggerFactory.getLogger(SampleService.class);

    private final MemberRepository members;
    private final FetchQueueRepository queue;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final boolean enabled;
    private final UUID id;

    public SampleService(MemberRepository members, FetchQueueRepository queue, TransactionTemplate tx,
                         ApplicationEventPublisher events,
                         @Value("${sample.enabled}") boolean enabled, @Value("${sample.member-id}") UUID id) {
        this.members = members;
        this.queue = queue;
        this.tx = tx;
        this.events = events;
        this.enabled = enabled;
        this.id = id;
    }

    // Built at startup so its films are matched before anyone clicks the button
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        if (!enabled) return;
        // A slow database at boot shouldn't take the whole app down, the button builds it on first click instead
        try {
            ensure();
        } catch (RuntimeException e) {
            log.warn("Sample member not built at startup, will retry on first request: {}", e.toString());
        }
    }

    // Creates it if missing. Two callers at once is fine, only the insert that wins writes the films
    public UUID ensure() {
        if (!enabled) throw new SampleDisabledException();
        if (members.exists(id)) return id;

        Export export = read();
        tx.executeWithoutResult(status -> {
            // Nobody holds the token, so "Seen it" for the sample stays in the browser
            if (!members.createWithId(id, EditTokens.hash(EditTokens.generate()))) return;
            members.replaceFilms(id, MemberFilm.fromExport(export));
            queue.enqueueUnmatched(id);
        });
        events.publishEvent(new FilmsQueued());
        return id;
    }

    public UUID id() {
        return id;
    }

    private static Export read() {
        try (InputStream zip = new ClassPathResource(FIXTURE).getInputStream()) {
            return ExportReader.read(zip);
        } catch (IOException | InvalidExportException e) {
            throw new IllegalStateException("Sample export " + FIXTURE + " is missing or broken", e);
        }
    }
}
