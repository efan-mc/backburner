package com.efang.tonightsreel.service;

import com.efang.tonightsreel.core.Affinity;
import com.efang.tonightsreel.core.Dealer;
import com.efang.tonightsreel.core.Mode;
import com.efang.tonightsreel.core.Pick;
import com.efang.tonightsreel.core.Picks;
import com.efang.tonightsreel.core.TasteProfile;
import com.efang.tonightsreel.core.Weights;
import com.efang.tonightsreel.dto.CardResponse;
import com.efang.tonightsreel.dto.CardResponse.NamespaceResponse;
import com.efang.tonightsreel.dto.CardResponse.TagResponse;
import com.efang.tonightsreel.dto.PicksResponse;
import com.efang.tonightsreel.exception.MemberNotFoundException;
import com.efang.tonightsreel.repository.MemberRepository;
import com.efang.tonightsreel.repository.PickRepository;
import com.efang.tonightsreel.repository.PickRepository.FilmInfo;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/*
    The profile is built per request: a few hundred rated rows take milliseconds,
    and nothing stored means nothing to go stale on re-upload
 */
@Service
public class PicksService {

    static final Weights WEIGHTS = Weights.SHIPPED;

    private final MemberRepository members;
    private final PickRepository films;

    public PicksService(MemberRepository members, PickRepository films) {
        this.members = members;
        this.films = films;
    }

    public PicksResponse picks(UUID member, Mode mode, Set<Integer> exclude, Integer pinned) {
        if (!members.touch(member)) throw new MemberNotFoundException(member);

        TasteProfile profile = TasteProfile.build(films.rated(member), Affinity.K);
        Picks dealt = Dealer.deal(mode.pool(films.watchlist(member)), profile, WEIGHTS,
                exclude, pinned, ThreadLocalRandom.current());

        // One round trip for the whole hand
        Map<Integer, FilmInfo> info = films.info(dealt.cards().stream().map(p -> p.entry().film().tmdbId()).toList());
        List<CardResponse> cards = dealt.cards().stream().map(p -> card(p, info)).toList();
        return new PicksResponse(mode.name().toLowerCase(), dealt.signal(), cards);
    }

    private static CardResponse card(Pick p, Map<Integer, FilmInfo> info) {
        FilmInfo f = info.get(p.entry().film().tmdbId());
        List<NamespaceResponse> namespaces = p.namespaces().stream()
                .map(ns -> new NamespaceResponse(ns.namespace().name(), round(ns.value()),
                        ns.tags().stream().map(t -> new TagResponse(t.tag(), round(t.value()))).toList()))
                .toList();
        return new CardResponse(f.tmdbId(), f.title(), f.year(), f.runtimeMinutes(),
                f.directors().isEmpty() ? null : String.join(" & ", f.directors()),
                f.cast(), f.tagline(), f.overview(), f.genres(), f.posterPath(), f.backdropPath(),
                round(f.voteAverage()), round(p.crowd()), round(p.taste()), round(p.predicted()),
                namespaces, p.topTags(), p.entry().dateAdded());
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}