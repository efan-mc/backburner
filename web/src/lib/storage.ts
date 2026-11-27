/** Per-member data kept in this browser. Every access is guarded: storage can be missing or throw. */
export interface StoredMember {
  editToken?: string;
  sample?: boolean;
}

const key = (memberId: string) => `tr:${memberId}`;

export function readMember(memberId: string): StoredMember {
  try {
    const raw = window.localStorage.getItem(key(memberId));
    if (!raw) return {};
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object") return {};
    const p = parsed as Record<string, unknown>;
    const out: StoredMember = {};
    if (typeof p.editToken === "string") out.editToken = p.editToken;
    if (p.sample === true) out.sample = true;
    return out;
  } catch {
    return {};
  }
}

export function writeMember(memberId: string, patch: StoredMember): void {
  try {
    // Never let an absent field (e.g. no editToken on a re-upload) wipe a stored one.
    const defined = Object.fromEntries(Object.entries(patch).filter(([, v]) => v !== undefined));
    const next = { ...readMember(memberId), ...defined };
    window.localStorage.setItem(key(memberId), JSON.stringify(next));
  } catch {
    // storage unavailable (private mode, blocked, full): the page still works
  }
}
