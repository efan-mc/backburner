import { useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useNavigate } from "react-router";
import { ApiError, reuploadExport } from "../api";
import { editTokenFor, rememberEditToken, rememberUpload } from "../lib/session";
import { DropZone } from "./DropZone";
import { EditKeyForm } from "./EditKeyForm";
import { Dialog, DialogContent, DialogDescription, DialogTitle } from "./ui/dialog";

export const WRONG_KEY = "That edit key doesn't match this list";

interface Props {
  memberId: string;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onNotFound: () => void;
}

/** Re-upload a fresh export to the same list (PUT /export), asking for the edit key first if we don't have it. */
export function UpdateExportDialog({ memberId, open, onOpenChange, onNotFound }: Props) {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [key, setKey] = useState<string | null>(() => editTokenFor(memberId) ?? null);
  const [keyError, setKeyError] = useState<string | null>(null);

  const onError = (e: unknown): string | null => {
    if (e instanceof ApiError && e.status === 403) {
      setKey(null);
      setKeyError(WRONG_KEY);
      return WRONG_KEY;
    }
    if (e instanceof ApiError && e.status === 404) {
      onOpenChange(false);
      onNotFound();
      return "This list has expired or the link is wrong";
    }
    return null;
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <div className="kicker">Same list, new export</div>
        <DialogTitle>Update your export</DialogTitle>
        {key == null ? (
          <>
            <DialogDescription>
              Updating replaces the films on this list. Paste the edit key you saved after your first upload.
            </DialogDescription>
            <EditKeyForm
              key={keyError ?? "fresh"}
              submitLabel="Continue"
              initialError={keyError}
              onSubmit={(k) => {
                setKeyError(null);
                setKey(k);
                return Promise.resolve(null);
              }}
            />
          </>
        ) : (
          <>
            <DialogDescription>
              Drop a newer Letterboxd export. Your link and edit key stay the same.
            </DialogDescription>
            <div className="dlg-drop">
              <DropZone
                upload={(file) => reuploadExport(memberId, file, key)}
                onError={onError}
                onUploaded={(res) => {
                  rememberEditToken(memberId, key);
                  rememberUpload({ ...res, memberId, editToken: undefined });
                  queryClient.removeQueries({ queryKey: ["jobs", memberId] });
                  queryClient.removeQueries({ queryKey: ["profile", memberId] });
                  onOpenChange(false);
                  void navigate(`/m/${memberId}`, { state: { reupload: Date.now() } });
                }}
              />
            </div>
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}
