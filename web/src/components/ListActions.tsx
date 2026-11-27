interface Props {
  sample: boolean;
  hasKey: boolean;
  onUpdate: () => void;
  onKey: () => void;
  onShare: () => void;
}

/** Header buttons on desktop; the same set sits under the action bar on phones. */
export function ListActions({ sample, hasKey, onUpdate, onKey, onShare }: Props) {
  return (
    <>
      {sample ? (
        <span className="ghostnote">The sample list can't be changed</span>
      ) : (
        <>
          {!hasKey && (
            <button type="button" className="ghostbtn" onClick={onKey}>
              Have an edit key?
            </button>
          )}
          <button type="button" className="ghostbtn" onClick={onUpdate}>
            Update export
          </button>
        </>
      )}
      <button type="button" className="ghostbtn" onClick={onShare}>
        Share list
      </button>
    </>
  );
}
