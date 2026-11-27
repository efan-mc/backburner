import { ArrowUpRight, Upload } from "lucide-react";
import { useState } from "react";
import { useDropzone } from "react-dropzone";
import { cn } from "../lib/cn";
import { EXPORT_URL } from "../lib/links";
import { BUSY, MAX_BYTES, precheck, uploadErrorMessage, uploadWithRetry, type Uploader } from "../lib/upload";
import type { UploadResponse } from "../types";

interface Props {
  onUploaded: (res: UploadResponse) => void;
  /** Defaults to a new-member upload; the update dialog passes a re-upload to the same list. */
  upload?: Uploader;
  /** Lets the caller handle some failures itself (e.g. 403/404 on re-upload). Return a message, or null to fall back. */
  onError?: (e: unknown) => string | null;
}

type State = { kind: "idle" } | { kind: "uploading" } | { kind: "busy" } | { kind: "error"; message: string };

export function DropZone({ onUploaded, upload, onError }: Props) {
  const [state, setState] = useState<State>({ kind: "idle" });
  const working = state.kind === "uploading" || state.kind === "busy";

  const start = async (file: File | undefined) => {
    if (!file || working) return;
    const bad = precheck(file);
    if (bad) {
      setState({ kind: "error", message: bad });
      return;
    }
    setState({ kind: "uploading" });
    try {
      const res = await uploadWithRetry(file, () => setState({ kind: "busy" }), upload);
      setState({ kind: "idle" });
      onUploaded(res);
    } catch (e) {
      setState({ kind: "error", message: onError?.(e) ?? uploadErrorMessage(e) });
    }
  };

  const { getRootProps, getInputProps, isDragActive, open } = useDropzone({
    accept: { "application/zip": [".zip"], "application/x-zip-compressed": [".zip"] },
    maxSize: MAX_BYTES,
    multiple: false,
    disabled: working,
    noKeyboard: true, // the "Choose file" button is the keyboard path
    // Rejected files still go through precheck so the message names the actual problem.
    onDrop: (accepted, rejected) => void start(accepted[0] ?? rejected[0]?.file),
  });

  return (
    <>
      <div
        {...getRootProps({ className: cn("drop", isDragActive && "over", working && "busy") })}
        data-testid="drop-zone"
      >
        <div className="zip" aria-hidden="true">
          <Upload size={26} strokeWidth={1.8} />
        </div>
        <div className="drop-wide">
          <h3>{working ? "Uploading your export…" : "Drop your export .zip here"}</h3>
          <p>
            <a href={EXPORT_URL} target="_blank" rel="noreferrer" onClick={(e) => e.stopPropagation()}>
              Get your export from Letterboxd
              <ArrowUpRight size={13} aria-hidden="true" />
            </a>
            <span>Settings → Data → Export your data</span>
          </p>
        </div>
        {/* Phones get the export as its own step: the Letterboxd app has no export, only the website does */}
        <div className="drop-phone">
          <h3>1. Export from Letterboxd</h3>
          <a className="secondary" href={EXPORT_URL} target="_blank" rel="noreferrer" onClick={(e) => e.stopPropagation()}>
            Open Letterboxd export
            <ArrowUpRight size={15} aria-hidden="true" />
          </a>
          <p>
            The Letterboxd app can't export. This opens the website, where it's under Settings → Data. If the app opens
            instead, long-press and choose Open in browser.
          </p>
          <h3>2. Upload the .zip</h3>
        </div>
        <button
          type="button"
          className="primary"
          disabled={working}
          aria-describedby="drop-msg"
          onClick={(e) => {
            e.stopPropagation();
            open();
          }}
        >
          {working ? "Uploading…" : "Choose file"}
        </button>
        <input {...getInputProps({ className: "sr-only" })} tabIndex={-1} aria-label="Letterboxd export zip" data-testid="file-input" />
      </div>
      <div id="drop-msg" aria-live="polite">
        {state.kind === "busy" && <p className="droperr info">{BUSY}</p>}
        {state.kind === "error" && (
          <p className="droperr" role="alert">
            {state.message}
          </p>
        )}
      </div>
    </>
  );
}
