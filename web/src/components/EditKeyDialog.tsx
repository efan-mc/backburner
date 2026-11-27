import { EditKeyForm } from "./EditKeyForm";
import { Dialog, DialogContent, DialogDescription, DialogTitle } from "./ui/dialog";

interface Props {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  /** Why we're asking; changes the copy. "seen" retries the seen request with the key. */
  reason: "seen" | "manual";
  onSubmit: (key: string) => Promise<string | null>;
}

export function EditKeyDialog({ open, onOpenChange, reason, onSubmit }: Props) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <div className="kicker">Edit key</div>
        <DialogTitle>{reason === "seen" ? "Marking films as seen needs your edit key" : "Have an edit key?"}</DialogTitle>
        <DialogDescription>
          {reason === "seen"
            ? "Paste the key you saved after uploading. This browser will remember it."
            : "Paste the key you saved after uploading. This browser will remember it, and it's checked the next time you mark a film as seen or update your export."}
        </DialogDescription>
        <EditKeyForm submitLabel={reason === "seen" ? "Mark as seen" : "Save key"} onSubmit={onSubmit} />
      </DialogContent>
    </Dialog>
  );
}
