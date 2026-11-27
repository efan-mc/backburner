import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { getJobs, isMissingList } from "../api";
import type { Jobs } from "../types";

export interface JobsState {
  jobs: Jobs | null;
  notFound: boolean;
  reconnecting: boolean;
  /** Rough seconds left from the observed rate; null until two samples show progress. */
  etaSeconds: number | null;
}

const RECONNECT_AFTER_MS = 10_000;
/** 404 is an expired list; 400 is an id that was never a list (a mistyped or truncated link). Both mean "lost". */
const is404 = (e: unknown) => isMissingList(e);

/** Polls /jobs every second until done; on failures backs off (1, 2, 4, 8 s) and flags "Reconnecting…" after 10 s. */
export function useJobs(memberId: string): JobsState {
  const [mountedAt] = useState(() => Date.now());
  const q = useQuery({
    queryKey: ["jobs", memberId],
    queryFn: ({ signal }) => getJobs(memberId, signal),
    retry: false,
    staleTime: 0,
    refetchInterval: (query) => {
      const { data, error, fetchFailureCount } = query.state;
      if (is404(error)) return false;
      if (error) return Math.min(8000, 1000 * 2 ** Math.max(0, fetchFailureCount - 1));
      return data?.done ? false : 1000;
    },
    refetchIntervalInBackground: true,
  });

  const jobs = q.data ?? null;
  const [first, setFirst] = useState<{ t: number; processed: number } | null>(null);
  if (jobs && !first) setFirst({ t: q.dataUpdatedAt, processed: jobs.matched + jobs.failed });

  let etaSeconds: number | null = null;
  if (jobs && first && !jobs.done) {
    const rate = (jobs.matched + jobs.failed - first.processed) / Math.max(0.001, (q.dataUpdatedAt - first.t) / 1000);
    if (rate > 0) etaSeconds = Math.max(1, Math.round(jobs.pending / rate));
  }

  const failingSince = q.dataUpdatedAt || mountedAt;
  const reconnecting = q.isError && !is404(q.error) && q.errorUpdatedAt - failingSince >= RECONNECT_AFTER_MS;

  return { jobs, notFound: is404(q.error), reconnecting, etaSeconds };
}
