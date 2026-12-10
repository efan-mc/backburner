import { useEffect, useReducer, useRef } from "react";
import { getPicks, isMissingList } from "../api";
import type { Mode } from "../types";
import { currentMode, initialPicks, needsPrefetch, picksReducer, prefetchExclude } from "./reducer";

export interface PicksError {
  notFound: boolean;
}

/** Owns the picks reducer and the requests it implies: fresh deals and the top-up prefetch. */
export function usePicks(memberId: string, sharedFilm: number | null, onNotFound: () => void) {
  const [state, dispatch] = useReducer(picksReducer, "tonight" as Mode, initialPicks);
  const filmRef = useRef<number | null>(sharedFilm);
  const notFoundRef = useRef(onNotFound);
  useEffect(() => {
    notFoundRef.current = onNotFound;
  }, [onNotFound]);

  const ms = currentMode(state);
  const { mode } = state;
  const { status, dealId, excludes } = ms;

  // Fresh deal whenever a mode enters "loading" with a new dealId.
  useEffect(() => {
    if (status !== "loading") return;
    const ctrl = new AbortController();
    const film = mode === "tonight" ? filmRef.current : null;
    getPicks(memberId, { mode, exclude: excludes, film }, ctrl.signal)
      .then((res) => {
        if (ctrl.signal.aborted) return;
        filmRef.current = null;
        dispatch({ type: "deal", mode, dealId, signal: res.signal, cards: res.cards });
      })
      .catch((e: unknown) => {
        if (ctrl.signal.aborted) return;
        if (isMissingList(e)) notFoundRef.current();
        dispatch({ type: "dealFailed", mode, dealId });
      });
    return () => ctrl.abort();
    // excludes are read at request time; a change to them alone must not refetch
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [memberId, mode, dealId, status]);

  // Top up before the stack runs dry so swiping never stalls. After a failure it waits 1 s, then 2 s.
  const wantMore = needsPrefetch(ms);
  const failures = ms.prefetchFailures;
  useEffect(() => {
    if (!wantMore) return;
    const exclude = prefetchExclude(ms);
    const timer = setTimeout(
      () => {
        dispatch({ type: "prefetchStart", mode });
        getPicks(memberId, { mode, exclude })
          .then((res) => dispatch({ type: "prefetched", mode, dealId, signal: res.signal, cards: res.cards }))
          .catch((e: unknown) => {
            if (isMissingList(e)) notFoundRef.current();
            dispatch({ type: "prefetchFailed", mode, dealId });
          });
      },
      failures === 0 ? 0 : 1000 * 2 ** (failures - 1),
    );
    return () => clearTimeout(timer);
    // failures is a dependency because a fast failure can batch with prefetchStart, leaving wantMore true throughout
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [wantMore, failures, memberId, mode, dealId]);

  return { state, dispatch };
}
