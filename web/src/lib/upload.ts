import { ApiError, uploadExport } from "../api";

export type Uploader = (file: File) => Promise<UploadResponse>;
import type { UploadResponse } from "../types";

export const MAX_BYTES = 20 * 1024 * 1024;
export const TOO_LARGE = "That file is over 20 MB. A Letterboxd export is usually under 1 MB.";
export const BUSY = "Busy right now, trying again…";
export const STILL_BUSY = "Still busy. Give it a minute and try again.";
export const NOT_ZIP = "That isn't a .zip. Letterboxd exports come as a zip file.";
export const RATE_LIMITED = "Too many uploads from this address, try again later.";
export const OFFLINE = "Couldn't reach Backburner. Check your connection and try again.";

export function uploadErrorMessage(e: unknown): string {
  if (!(e instanceof ApiError)) return "Something went wrong. Try again.";
  switch (e.status) {
    case 0:
      return OFFLINE;
    case 400:
      return e.detail || "That doesn't look like a Letterboxd export.";
    case 413:
      return TOO_LARGE;
    case 429:
      // Rate limited: never auto-retried, unlike 503.
      return e.detail || RATE_LIMITED;
    case 503:
      return STILL_BUSY;
    default:
      return e.detail || `Something went wrong (${e.status}). Try again.`;
  }
}

/** Client-side checks that save a pointless upload. Returns an error message or null. */
export function precheck(file: File): string | null {
  if (file.size > MAX_BYTES) return TOO_LARGE;
  if (!/\.zip$/i.test(file.name)) return NOT_ZIP;
  return null;
}

const DEFAULT_RETRY_S = 5;
const sleep = (ms: number) => new Promise<void>((r) => setTimeout(r, ms));

/** Uploads, and on 503 waits for Retry-After then tries exactly once more. */
export async function uploadWithRetry(
  file: File,
  onBusy: () => void,
  upload: Uploader = uploadExport,
  wait = sleep,
): Promise<UploadResponse> {
  try {
    return await upload(file);
  } catch (e) {
    if (!(e instanceof ApiError) || e.status !== 503) throw e;
    onBusy();
    const seconds = Math.min(60, Math.max(1, e.retryAfter ?? DEFAULT_RETRY_S));
    await wait(seconds * 1000);
    return upload(file);
  }
}
