import type { UploadResponse } from "../types";
import { readMember, writeMember } from "./storage";

/**
 * In-memory facts about members this tab touched. The upload response only lives here, so the
 * "Save your link and edit key" card shows once, right after the upload. Tokens are mirrored in
 * memory so the page still works when localStorage is unavailable.
 */
const freshUploads = new Map<string, UploadResponse>();
const tokens = new Map<string, string>();
const samples = new Set<string>();

export function rememberUpload(res: UploadResponse): void {
  freshUploads.set(res.memberId, res);
  // A re-upload response has no editToken: keep whatever we already had.
  if (res.editToken) rememberEditToken(res.memberId, res.editToken);
}

export function rememberEditToken(memberId: string, editToken: string): void {
  tokens.set(memberId, editToken);
  writeMember(memberId, { editToken });
}

export function rememberSample(memberId: string): void {
  samples.add(memberId);
  writeMember(memberId, { sample: true });
}

export function freshUpload(memberId: string): UploadResponse | undefined {
  return freshUploads.get(memberId);
}

export function editTokenFor(memberId: string): string | undefined {
  return tokens.get(memberId) ?? readMember(memberId).editToken;
}

export function isSample(memberId: string): boolean {
  return samples.has(memberId) || readMember(memberId).sample === true;
}
