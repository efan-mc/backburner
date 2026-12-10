import { useCallback, useEffect, useRef, useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { ApiError, getProfile, markSeen } from "../api";
import { ActionBar } from "../components/ActionBar";
import { Backdrop } from "../components/Backdrop";
import { Brand } from "../components/Brand";
import { CardStack, type StackControl, type SwipeDir } from "../components/CardStack";
import { DetailsPanel } from "../components/DetailsPanel";
import { EditKeyDialog } from "../components/EditKeyDialog";
import { EmptyPicks } from "../components/EmptyPicks";
import { ListActions } from "../components/ListActions";
import { UpdateExportDialog, WRONG_KEY } from "../components/UpdateExportDialog";
import { Footer } from "../components/Footer";
import { ListPanel } from "../components/ListPanel";
import { ProgressDots } from "../components/ProgressDots";
import { SignalLine } from "../components/SignalLine";
import { TastePanel } from "../components/TastePanel";
import { UpNext } from "../components/UpNext";
import { ToggleGroup, ToggleGroupItem } from "../components/ui/toggle-group";
import { copyText, memberLink } from "../lib/clipboard";
import { editTokenFor, isSample, rememberEditToken } from "../lib/session";
import { useToast } from "../lib/toast";
import { useReducedMotion } from "../lib/useReducedMotion";
import { currentBatch, currentMode, isExhausted, prefetchStalled, queueCards } from "../picks/reducer";
import { usePicks } from "../picks/usePicks";
import type { Card, Mode } from "../types";
import { Watching } from "./Watching";

interface Props {
  memberId: string;
  film: number | null;
  onNotFound: () => void;
}

const MODES: { mode: Mode; label: string }[] = [
  { mode: "tonight", label: "Tonight" },
  { mode: "backlog", label: "Clear the backlog" },
];

export function Picks({ memberId, film, onNotFound }: Props) {
  const toast = useToast();
  const reduced = useReducedMotion();
  const { state, dispatch } = usePicks(memberId, film, onNotFound);
  const ms = currentMode(state);
  const queue = queueCards(ms);
  const top = queue[0] ?? null;
  const batch = currentBatch(ms);
  const exhausted = isExhausted(ms);
  const stalled = prefetchStalled(ms);
  const firstOfRound = ms.dealt[0];
  const topPickId = firstOfRound && ms.batchOf[firstOfRound.tmdbId] === 0 ? firstOfRound.tmdbId : null;

  const [flippedId, setFlippedId] = useState<number | null>(null);
  const [hot, setHot] = useState<SwipeDir | null>(null);
  const control = useRef<StackControl>(null);
  const profile =
    useQuery({ queryKey: ["profile", memberId], queryFn: ({ signal }) => getProfile(memberId, signal), retry: 1 }).data ??
    null;
  const seen = useMutation({
    mutationFn: ({ tmdbId, token }: { tmdbId: number; token: string }) => markSeen(memberId, tmdbId, token),
  });

  const flip = useCallback(() => {
    if (top) setFlippedId((f) => (f === top.tmdbId ? null : top.tmdbId));
  }, [top]);

  const sample = isSample(memberId);
  const [updateOpen, setUpdateOpen] = useState(false);
  const [keyPrompt, setKeyPrompt] = useState<{ reason: "seen" | "manual"; card?: Card } | null>(null);
  const keyResolve = useRef<((ok: boolean) => void) | null>(null);
  const [hasKey, setHasKey] = useState(() => editTokenFor(memberId) != null);
  const dialogOpen = updateOpen || keyPrompt != null;

  /** Ask for the edit key; resolves true once a "seen" with that key succeeded, false if dismissed. */
  const askForKey = (card: Card) =>
    new Promise<boolean>((resolve) => {
      keyResolve.current = resolve;
      setKeyPrompt({ reason: "seen", card });
    });

  const closeKeyPrompt = (ok: boolean) => {
    keyResolve.current?.(ok);
    keyResolve.current = null;
    setKeyPrompt(null);
  };

  const submitKey = async (key: string): Promise<string | null> => {
    const card = keyPrompt?.card;
    if (!card) {
      rememberEditToken(memberId, key);
      setHasKey(true);
      setKeyPrompt(null);
      toast("Edit key saved in this browser");
      return null;
    }
    try {
      await seen.mutateAsync({ tmdbId: card.tmdbId, token: key });
    } catch (e) {
      if (e instanceof ApiError && e.status === 403) return WRONG_KEY;
      if (e instanceof ApiError && e.status === 404) {
        rememberEditToken(memberId, key);
        setHasKey(true);
        closeKeyPrompt(true);
        return null;
      }
      return "Couldn't check that key. Try again.";
    }
    rememberEditToken(memberId, key);
    setHasKey(true);
    closeKeyPrompt(true);
    return null;
  };

  const confirm = async (card: Card, dir: SwipeDir): Promise<boolean> => {
    if (dir !== "seen" || sample) return true;
    const token = editTokenFor(memberId);
    if (!token) return askForKey(card);
    try {
      await seen.mutateAsync({ tmdbId: card.tmdbId, token });
      return true;
    } catch (e) {
      if (e instanceof ApiError && e.status === 403) {
        toast("That needs your edit key");
        return askForKey(card);
      }
      if (e instanceof ApiError && e.status === 404) return true;
      toast("Couldn't save that. Check your connection and try again.");
      return false;
    }
  };

  const onDone = (card: Card, dir: SwipeDir) => {
    setHot(null);
    if (dir === "no") {
      dispatch({ type: "pass", tmdbId: card.tmdbId });
      toast(`Not tonight: ${card.title}`);
    } else if (dir === "seen") {
      dispatch({ type: "seen", tmdbId: card.tmdbId });
      if (isSample(memberId)) toast(`Marked as seen: ${card.title} (the sample list doesn't save)`);
      else if (!editTokenFor(memberId)) toast(`Marked as seen on this device only: ${card.title}`);
      else toast(`Marked as seen: ${card.title}`);
    } else {
      dispatch({ type: "watch", tmdbId: card.tmdbId });
    }
  };

  // Desktop keys: ← not tonight, ↑ seen, → watch, Space flip.
  useEffect(() => {
    if (state.watching || dialogOpen) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.altKey || e.ctrlKey || e.metaKey) return;
      const t = e.target as HTMLElement | null;
      if (t?.closest("input, textarea, select, [contenteditable]")) return;
      const dir: SwipeDir | null =
        e.key === "ArrowLeft" ? "no" : e.key === "ArrowRight" ? "yes" : e.key === "ArrowUp" ? "seen" : null;
      if (dir) {
        if (!top) return;
        e.preventDefault();
        control.current?.go(dir);
        // A button clicked with the mouse keeps focus; space should still flip, not press it again.
        // Only a button reached with the keyboard (focus-visible) keeps space for itself
      } else if (e.key === " " && top && !(t?.closest("button, a") && t.matches(":focus-visible"))) {
        e.preventDefault();
        flip();
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [state.watching, dialogOpen, top, flip]);

  const setMode = (mode: Mode) => {
    setFlippedId(null);
    dispatch({ type: "setMode", mode });
  };

  if (state.watching) {
    return (
      <Watching
        memberId={memberId}
        card={state.watching}
        onBack={() => {
          setFlippedId(null);
          dispatch({ type: "restore" });
        }}
      />
    );
  }

  const shareList = async () => {
    toast((await copyText(memberLink(memberId))) ? "Link copied" : "Couldn't copy the link");
  };

  let stage;
  if (ms.status === "error" || stalled) {
    stage = (
      <div className="empty">
        <h2>Couldn't deal your picks</h2>
        <p>Something went wrong talking to the server.</p>
        <button type="button" className="primary" onClick={() => dispatch({ type: "requestDeal" })}>
          Try again
        </button>
      </div>
    );
  } else if (exhausted) {
    stage = <EmptyPicks mode={state.mode} count={ms.dealt.length} onRedeal={() => dispatch({ type: "redeal" })} />;
  } else if (ms.status === "loading" || !top) {
    stage = <div className="deckload" aria-label="Dealing your picks" role="img" />;
  } else {
    stage = (
      <CardStack
        cards={queue}
        mode={state.mode}
        flippedId={flippedId}
        topPickId={topPickId}
        reducedMotion={reduced}
        control={control}
        onFlip={flip}
        onHot={setHot}
        confirm={confirm}
        onDone={onDone}
      />
    );
  }

  const announce = top
    ? `${top.title}${top.year ? `, ${top.year}` : ""}. Predicted ${top.predicted.toFixed(1)} stars for you.`
    : exhausted
      ? "No picks left. Deal again for a fresh set."
      : "";

  return (
    <div className="screen">
      <main>
        <div className="dhero">
          <Backdrop card={top} />
          <div className="scrim" aria-hidden="true" />
          <nav className="topnav dnav" aria-label="Main">
            <Brand />
            <ToggleGroup
              type="single"
              value={state.mode}
              onValueChange={(v) => {
                if (v === "tonight" || v === "backlog") setMode(v);
              }}
              aria-label="Which picks"
            >
              {MODES.map((m) => (
                <ToggleGroupItem key={m.mode} value={m.mode}>
                  {m.label}
                </ToggleGroupItem>
              ))}
            </ToggleGroup>
            <div className="navr">
              <ListActions sample={sample} hasKey={hasKey} onUpdate={() => setUpdateOpen(true)} onKey={() => setKeyPrompt({ reason: "manual" })} onShare={() => void shareList()} />
            </div>
          </nav>
          <div className="stage">
            <div className="deckcol">
              <SignalLine signal={ms.status === "ready" ? ms.signal : null} />
              <ProgressDots cards={batch.cards} topId={top?.tmdbId ?? null} verdicts={ms.verdicts} />
              <div className="deck">{stage}</div>
              <ActionBar hot={hot} disabled={!top} onAction={(d) => control.current?.go(d)} />
              <div className="phonelinks">
                <ListActions sample={sample} hasKey={hasKey} onUpdate={() => setUpdateOpen(true)} onKey={() => setKeyPrompt({ reason: "manual" })} onShare={() => void shareList()} />
              </div>
              <div className="sr-only" aria-live="polite" aria-atomic="true" data-testid="announcer">
                {announce}
              </div>
            </div>
            <DetailsPanel card={top} mode={state.mode} position={{ index: batch.index, of: batch.cards.length }} />
          </div>
        </div>
        <UpNext mode={state.mode} dealt={ms.dealt} topId={top?.tmdbId ?? null} verdicts={ms.verdicts} />
        <section className="more" aria-label="Your taste and your list">
          <div className="grid2">
            <TastePanel profile={profile} />
            <ListPanel profile={profile} />
          </div>
        </section>
      </main>
      {!sample && (
        <UpdateExportDialog memberId={memberId} open={updateOpen} onOpenChange={setUpdateOpen} onNotFound={onNotFound} />
      )}
      <EditKeyDialog
        open={keyPrompt != null}
        reason={keyPrompt?.reason ?? "manual"}
        onOpenChange={(open) => {
          if (!open) closeKeyPrompt(false);
        }}
        onSubmit={submitKey}
      />
      <div style={{ marginTop: 30 }}>
        <Footer note="Backburner ranks your Letterboxd watchlist by how much you'll enjoy each film." />
      </div>
    </div>
  );
}
