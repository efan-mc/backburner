import type { Card, NamespaceContribution } from "../types";
import { NAMESPACE_ORDER } from "../lib/format";

/** Namespaces in the order the card back and why-box show them: keywords, director, genre. */
export function orderedNamespaces(card: Card): NamespaceContribution[] {
  return [...card.namespaces].sort(
    (a, b) => NAMESPACE_ORDER.indexOf(a.namespace) - NAMESPACE_ORDER.indexOf(b.namespace),
  );
}
