import { CircleAlert, Layers, ListOrdered, Lock, Play, Star, Trash2 } from "lucide-react";
import { useEffect, useState, type CSSProperties } from "react";
import { useNavigate } from "react-router";
import { createSample } from "../api";
import { DropZone } from "../components/DropZone";
import { Footer } from "../components/Footer";
import { Brand } from "../components/Brand";
import { posterUrl } from "../lib/images";
import { WALL_POSTERS } from "../lib/wallPosters";
import { MODEL_URL, REPO_URL } from "../lib/links";
import { rememberSample, rememberUpload } from "../lib/session";
import { useToast } from "../lib/toast";
import { useReducedMotion } from "../lib/useReducedMotion";
import type { UploadResponse } from "../types";

const INTRO_KEY = "tr:intro";
// Title card, then the wall and hero; the CSS timings in .intro-* add up to this
const INTRO_MS = 1700;

function seenIntro(): boolean {
  try {
    return sessionStorage.getItem(INTRO_KEY) === "1";
  } catch {
    return true;
  }
}

/**
    "playing": first visit of a session, title card then the wall. "short": every later visit, just the wall
    dealing in. "done": the full intro has finished on this visit, or motion is reduced. Skips on any click or key
 */
function useIntro(): "playing" | "short" | "done" {
  const reduced = useReducedMotion();
  const [state, setState] = useState<"playing" | "short" | "done">(() =>
    reduced ? "done" : seenIntro() ? "short" : "playing");
  useEffect(() => {
    if (state !== "playing") return;
    try {
      sessionStorage.setItem(INTRO_KEY, "1");
    } catch {
      // It'll just play again next time
    }
    const finish = () => setState("done");
    const timer = setTimeout(finish, INTRO_MS);
    window.addEventListener("pointerdown", finish, { once: true });
    window.addEventListener("keydown", finish, { once: true });
    return () => {
      clearTimeout(timer);
      window.removeEventListener("pointerdown", finish);
      window.removeEventListener("keydown", finish);
    };
  }, [state]);
  return state;
}

export function Landing() {
  const navigate = useNavigate();
  const toast = useToast();
  const [sampleBusy, setSampleBusy] = useState(false);
  const intro = useIntro();

  const onUploaded = (res: UploadResponse) => {
    rememberUpload(res);
    void navigate(`/m/${res.memberId}`);
  };

  const trySample = async () => {
    setSampleBusy(true);
    try {
      const res = await createSample();
      rememberSample(res.memberId);
      toast("Loaded the sample watchlist");
      void navigate(`/m/${res.memberId}`);
    } catch {
      toast("Couldn't load the sample. Try again in a moment.");
      setSampleBusy(false);
    }
  };

  return (
    <div className={`screen${intro === "playing" ? " intro-playing" : intro === "short" ? " intro-short" : ""}`}>
      {intro === "playing" && (
        <div className="intro-card" aria-hidden="true">
          <span className="intro-a">Back</span><i className="intro-b">burner</i>
        </div>
      )}
      <main>
        <div className="hero">
          <div className="wall" aria-hidden="true">
            {WALL_POSTERS.map((path, i) => (
              <div key={path} style={{ "--i": i } as CSSProperties}>
                <img src={posterUrl(path, "w185") ?? undefined} alt="" loading="eager" draggable={false} />
              </div>
            ))}
          </div>
          <div className="wallfade" aria-hidden="true" />
          <nav className="topnav" aria-label="Main">
            <Brand />
            <div className="navl">
              <a href="#how">How it works</a>
              <a href={MODEL_URL} target="_blank" rel="noreferrer">
                The model
              </a>
              <a href={REPO_URL} target="_blank" rel="noreferrer">
                GitHub
              </a>
            </div>
          </nav>
          <div className="hc">
            <div className="kicker">Works with your Letterboxd export</div>
            <h1 className="big">
              Get your watchlist off the <i>back burner.</i>
            </h1>
            <p className="lede">
              Upload your Letterboxd export. Backburner learns where your taste parts ways with the audience, then deals
              you the films on your list you'll actually enjoy.
            </p>
            <DropZone onUploaded={onUploaded} />
            <div className="alt">
              <button type="button" className="secondary" onClick={() => void trySample()} disabled={sampleBusy}>
                <Play size={15} fill="currentColor" strokeWidth={0} style={{ color: "var(--color-amber)" }} aria-hidden="true" />
                {sampleBusy ? "Loading the sample…" : "Try a sample watchlist"}
              </button>
              <span>No export to hand?</span>
            </div>
            <div className="trust">
              <span>
                <Lock size={14} aria-hidden="true" />
                No account
              </span>
              <span>
                <Trash2 size={14} aria-hidden="true" />
                Deleted 30 days after last visit
              </span>
              <span>
                <ListOrdered size={14} aria-hidden="true" />
                Only titles, years and ratings kept
              </span>
            </div>
          </div>
        </div>
        <section className="steps" id="how" aria-label="How it works">
          <div className="step">
            <div className="n">1</div>
            <h3>Upload your export</h3>
            <p>Download it from Letterboxd and drop it in. We only read your watchlist, ratings and what you've watched.</p>
          </div>
          <div className="step">
            <div className="n">2</div>
            <h3>We match it to TMDB</h3>
            <p>Each film is looked up on TMDB for its genres, director and themes.</p>
          </div>
          <div className="step">
            <div className="n">3</div>
            <h3>Swipe tonight's picks</h3>
            <p>Your best matches come up one at a time, with the reason for each.</p>
          </div>
        </section>
        <div className="sh2">
          <h2>Why it beats scrolling</h2>
          <a className="link" href={MODEL_URL} target="_blank" rel="noreferrer">
            For the curious: how the model works →
          </a>
        </div>
        <section className="perks" aria-label="Why it beats scrolling">
          <div className="perk">
            <div className="ic" aria-hidden="true">
              <Star size={20} strokeWidth={1.8} />
            </div>
            <h3>Picks that fit you</h3>
            <p>Not just what's popular. It learns which films you rate higher or lower than most people, and ranks your list around that.</p>
          </div>
          <div className="perk">
            <div className="ic" aria-hidden="true">
              <CircleAlert size={20} strokeWidth={1.8} />
            </div>
            <h3>Every pick explained</h3>
            <p>See why it was chosen, what people generally think of it, and the things you love that tipped it over.</p>
          </div>
          <div className="perk">
            <div className="ic" aria-hidden="true">
              <Layers size={20} strokeWidth={1.8} />
            </div>
            <h3>Swipe, don't scroll</h3>
            <p>Not in the mood? Swipe it away and the next good option is already waiting. A decision in under a minute.</p>
          </div>
          <div className="perk">
            <div className="ic" aria-hidden="true">
              <Lock size={20} strokeWidth={1.8} />
            </div>
            <h3>Private by default</h3>
            <p>No account, no email. Your list is deleted 30 days after your last visit.</p>
          </div>
        </section>
      </main>
      <Footer note="A portfolio project. Weights fitted on one person's ratings, see limitations." />
    </div>
  );
}
