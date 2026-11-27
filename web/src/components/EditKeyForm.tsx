import { useId, useState, type FormEvent } from "react";

interface Props {
  submitLabel: string;
  /** Resolve null on success, or an error message to show (the form stays put). */
  onSubmit: (key: string) => Promise<string | null>;
  initialError?: string | null;
}

/** Paste field for the edit key. Only checks it isn't empty; the server decides if it's right. */
export function EditKeyForm({ submitLabel, onSubmit, initialError = null }: Props) {
  const id = useId();
  const [key, setKey] = useState("");
  const [error, setError] = useState<string | null>(initialError);
  const [busy, setBusy] = useState(false);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const trimmed = key.trim();
    if (!trimmed) {
      setError("Paste your edit key first.");
      return;
    }
    setBusy(true);
    setError(null);
    const message = await onSubmit(trimmed);
    setBusy(false);
    if (message) setError(message);
  };

  return (
    <form className="keyform" onSubmit={(e) => void submit(e)} noValidate>
      <label htmlFor={id}>Edit key</label>
      <input
        id={id}
        className="keyinput"
        value={key}
        onChange={(e) => setKey(e.target.value)}
        autoComplete="off"
        autoCapitalize="off"
        spellCheck={false}
        placeholder="Paste the key you saved after uploading"
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${id}-err` : undefined}
        data-testid="edit-key-input"
      />
      {error && (
        <p id={`${id}-err`} className="droperr" role="alert">
          {error}
        </p>
      )}
      <button type="submit" className="primary" disabled={busy}>
        {busy ? "Checking…" : submitLabel}
      </button>
    </form>
  );
}
