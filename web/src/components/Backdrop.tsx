import { AnimatePresence, motion } from "motion/react";
import { backdropBg } from "../lib/images";
import type { Card } from "../types";

export function Backdrop({ card }: { card: Card | null }) {
  return (
    <div className="backdrop" aria-hidden="true">
      <AnimatePresence initial={false}>
        {card && (
          <motion.div
            key={card.tmdbId}
            style={{ background: backdropBg(card.tmdbId, card.backdropPath) }}
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 1, ease: "easeOut" }}
          />
        )}
      </AnimatePresence>
    </div>
  );
}
