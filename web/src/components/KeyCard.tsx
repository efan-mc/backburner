import { useState } from "react";
import { copyText, memberLink } from "../lib/clipboard";
import { useToast } from "../lib/toast";

interface Props {
  memberId: string;
  editToken: string;
}

const mask = (t: string) => (t.length <= 12 ? "•".repeat(t.length) : `${t.slice(0, 8)}${"•".repeat(12)}${t.slice(-4)}`);

export function KeyCard({ memberId, editToken }: Props) {
  const toast = useToast();
  const [shown, setShown] = useState(false);
  const link = memberLink(memberId);
  const copy = async (text: string, what: string) => {
    toast((await copyText(text)) ? `${what} copied` : `Couldn't copy. Select it and copy by hand.`);
  };
  return (
    <section className="keycard" aria-labelledby="keycard-h">
      <div className="kicker">Before you go anywhere</div>
      <h2 id="keycard-h">Save your link and edit key</h2>
      <p>
        There are no accounts. The link opens your picks; the key lets you re-upload or mark films as seen. We can't
        show the key again.
      </p>
      <div className="field">
        <small>Your link</small>
        <div className="box">
          <span>{link.replace(/^https?:\/\//, "")}</span>
          <button type="button" onClick={() => void copy(link, "Link")} aria-label="Copy your link">
            Copy
          </button>
        </div>
      </div>
      <div className="field">
        <small>Edit key</small>
        <div className="box">
          <span data-testid="edit-key">{shown ? editToken : mask(editToken)}</span>
          <button type="button" onClick={() => setShown((s) => !s)} aria-pressed={shown} aria-label={shown ? "Hide edit key" : "Show edit key"}>
            {shown ? "Hide" : "Show"}
          </button>
          <button type="button" onClick={() => void copy(editToken, "Edit key")} aria-label="Copy edit key">
            Copy
          </button>
        </div>
      </div>
      <div className="warn">This browser remembers it too, but clearing site data loses it.</div>
    </section>
  );
}
