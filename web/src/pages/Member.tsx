import { useCallback, useEffect, useState } from "react";
import { useLocation, useParams, useSearchParams } from "react-router";
import { Brand } from "../components/Brand";
import { freshUpload } from "../lib/session";
import { useJobs } from "../lib/useJobs";
import { Lost } from "./Lost";
import { Matching } from "./Matching";
import { Picks } from "./Picks";

export function MemberPage() {
  const { memberId = "" } = useParams();
  const [params] = useSearchParams();
  const raw = params.get("film");
  const film = raw && /^\d+$/.test(raw) ? Number(raw) : null;
  // A re-upload navigates here with fresh state, which remounts Member onto the matching screen.
  const reupload = (useLocation().state as { reupload?: number } | null)?.reupload ?? "";
  return <Member key={`${memberId}:${reupload}`} memberId={memberId} film={film} />;
}

function Member({ memberId, film }: { memberId: string; film: number | null }) {
  const [upload] = useState(() => freshUpload(memberId));
  const { jobs, notFound, reconnecting, etaSeconds } = useJobs(memberId);
  const [opened, setOpened] = useState(false);
  const [lost, setLost] = useState(false);
  const [doneOnArrival, setDoneOnArrival] = useState<boolean | null>(null);
  if (jobs && doneOnArrival === null) setDoneOnArrival(jobs.done);
  const onNotFound = useCallback(() => setLost(true), []);

  const showPicks = opened || (!upload && doneOnArrival === true);
  useEffect(() => {
    if (showPicks) window.scrollTo(0, 0);
  }, [showPicks]);

  if (lost || notFound) return <Lost />;
  if (showPicks) {
    return <Picks memberId={memberId} film={film} onNotFound={onNotFound} />;
  }
  if (!upload && doneOnArrival === null && !reconnecting) {
    return (
      <div className="screen">
        <nav className="topnav" aria-label="Main">
          <Brand />
        </nav>
        <main className="lost" aria-busy="true">
          <div className="kicker">Opening your list…</div>
        </main>
      </div>
    );
  }
  return (
    <Matching
      memberId={memberId}
      jobs={jobs}
      reconnecting={reconnecting}
      etaSeconds={etaSeconds}
      upload={upload}
      onOpen={() => setOpened(true)}
    />
  );
}
