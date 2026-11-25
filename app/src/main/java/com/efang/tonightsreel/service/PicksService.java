package com.efang.tonightsreel.service;

import com.efang.tonightsreel.core.*;
import com.efang.tonightsreel.dto.CardResponse;
import com.efang.tonightsreel.dto.CardResponse.NamespaceResponse;
import com.efang.tonightsreel.dto.CardResponse.TagResponse;
import com.efang.tonightsreel.dto.PicksResponse;
import com.efang.tonightsreel.dto.ProfileResponse;
import com.efang.tonightsreel.exception.FilmNotOnListException;
import com.efang.tonightsreel.exception.MemberNotFoundException;
import com.efang.tonightsreel.exception.WrongEditTokenException;
import com.efang.tonightsreel.repository.MemberRepository;
import com.efang.tonightsreel.repository.PickRepository;
import com.efang.tonightsreel.repository.PickRepository.FilmInfo;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/*
    The profile is built per request
 */
@Service
public class PicksService {

    static final Weights WEIGHTS = Weights.SHIPPED;

    // Taste panel: a tag needs this many rated films
    static final int MIN_TAG_FILMS = 3;
    static final int TASTE_TAGS = 5;
    static final int UNMATCHED_SHOWN = 200;
    // "Because you rated" rows per card
    static final int EVIDENCE_SHOWN = 3;

    private static final List<Namespace> SHOWN = Arrays.stream(Namespace.values())
            .filter(ns -> WEIGHTS.of(ns) > 0)
            .toList();

    private final MemberRepository members;
    private final PickRepository films;

    public PicksService(MemberRepository members, PickRepository films) {
        this.members = members;
        this.films = films;
    }

    public PicksResponse picks(UUID member, Mode mode, Set<Integer> exclude, Integer pinned) {
        if (!members.touch(member)) throw new MemberNotFoundException(member);

        List<Rated> rated = films.rated(member);
        TasteProfile profile = TasteProfile.build(rated, Affinity.K);
        Picks dealt = Dealer.deal(mode.pool(films.watchlist(member)), profile, WEIGHTS,
                exclude, pinned, ThreadLocalRandom.current());

        Map<Integer, List<RatedEvidence>> evidence = new HashMap<>();
        Set<Integer> ids = new HashSet<>();
        for (Pick p : dealt.cards()) {
            int id = p.entry().film().tmdbId();
            List<RatedEvidence> because = Evidence.becauseYouRated(p.entry().film(), rated, profile, WEIGHTS, EVIDENCE_SHOWN);
            evidence.put(id, because);
            ids.add(id);
            because.forEach(e -> ids.add(e.tmdbId()));
        }
        // One round trip for the cards and every film they cite
        Map<Integer, FilmInfo> info = films.info(ids);
        List<CardResponse> cards = dealt.cards().stream()
                .map(p -> card(p, info, evidence.get(p.entry().film().tmdbId())))
                .toList();
        return new PicksResponse(mode.name().toLowerCase(), dealt.signal(), cards);
    }

    public ProfileResponse profile(UUID member) {
        if (!members.touch(member)) throw new MemberNotFoundException(member);

        TasteProfile profile = TasteProfile.build(films.rated(member), Affinity.K);
        PickRepository.ListCounts counts = films.counts(member);
        return new ProfileResponse(counts.watchlist(), counts.rated(), counts.matched(),
                tasteTags(profile.strongest(SHOWN, MIN_TAG_FILMS, TASTE_TAGS, true)),
                tasteTags(profile.strongest(SHOWN, MIN_TAG_FILMS, TASTE_TAGS, false)),
                films.unmatched(member, UNMATCHED_SHOWN).stream()
                        .map(u -> new ProfileResponse.UnmatchedFilm(u.title(), u.year()))
                        .toList());
    }

    // Same token check as re-upload: wrong token before anything is written
    public void markSeen(UUID member, String editToken, int tmdbId) {
        byte[] hash = members.editTokenHash(member).orElseThrow(() -> new MemberNotFoundException(member));
        if (!EditTokens.matches(editToken, hash)) throw new WrongEditTokenException();
        if (members.markSeen(member, tmdbId) == 0) throw new FilmNotOnListException(member, tmdbId);
    }

    private static CardResponse card(Pick p, Map<Integer, FilmInfo> info, List<RatedEvidence> because) {
        FilmInfo f = info.get(p.entry().film().tmdbId());
        List<NamespaceResponse> namespaces = p.namespaces().stream()
                .map(ns -> new NamespaceResponse(ns.namespace().name(), round(ns.value()),
                        ns.tags().stream().map(t -> new TagResponse(t.tag(), round(t.value()))).toList()))
                .toList();
        return new CardResponse(f.tmdbId(), f.title(), f.year(), f.runtimeMinutes(),
                f.directors().isEmpty() ? null : String.join(" & ", f.directors()),
                f.cast(), f.tagline(), f.overview(), f.genres(), f.posterPath(), f.backdropPath(),
                round(f.voteAverage()), round(p.crowd()), round(p.taste()), round(p.predicted()),
                namespaces, p.topTags(), p.entry().dateAdded(),
                because.stream()
                        .map(e -> {
                            FilmInfo rated = info.get(e.tmdbId());
                            return new CardResponse.RatedFilmResponse(rated.title(), rated.year(), e.rating(), e.sharedTags());
                        })
                        .toList());
    }

    private static List<ProfileResponse.TasteTag> tasteTags(List<TagAffinity> tags) {
        return tags.stream().map(t -> new ProfileResponse.TasteTag(t.namespace().name(), t.tag(), round(t.value()))).toList();
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}