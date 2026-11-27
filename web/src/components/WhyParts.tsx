import { Fragment } from "react";
import { barStyle, capitalise, NAMESPACE_LABEL, signed, stars, tone } from "../lib/format";
import type { Card, NamespaceContribution, TagValue } from "../types";

/** "TMDB rates it 7.8, which for you usually means 3.8★. Your taste adds +0.4." */
export function CrowdSentence({ card }: { card: Card }) {
  const t = card.taste;
  return (
    <>
      TMDB rates it <b>{card.tmdbRating.toFixed(1)}</b>, which for you usually means <b>{stars(card.crowd)}</b>. Your
      taste {t >= 0 ? "adds" : "takes off"} <b className={tone(t)}>{signed(t)}</b>.
    </>
  );
}

/** Desktop why panel: audience score, then what your taste does to it */
export function WhyRows({ card }: { card: Card }) {
  const t = card.taste;
  return (
    <div className="whyrows">
      <div>
        <span>
          Audience <em>· TMDB {card.tmdbRating.toFixed(1)}</em>
        </span>
        <b>{stars(card.crowd)}</b>
      </div>
      <div>
        <span>Your taste</span>
        <b className={tone(t)}>{signed(t)}</b>
      </div>
    </div>
  );
}

/** "3.8 audience + 0.4 taste = 4.2★" */
export function SumLine({ card }: { card: Card }) {
  const t = card.taste;
  return (
    <div className="eq" aria-label={`${card.crowd.toFixed(1)} audience ${t >= 0 ? "plus" : "minus"} ${Math.abs(t).toFixed(1)} taste equals ${card.predicted.toFixed(1)} stars`}>
      <span>{card.crowd.toFixed(1)} audience</span>
      <em>{t >= 0 ? "+" : "−"}</em>
      <span className={`a${t < 0 ? " neg" : ""}`}>{Math.abs(t).toFixed(1)} taste</span>
      <em>=</em>
      <span>{stars(card.predicted)}</span>
    </div>
  );
}

export function TagList({ tags }: { tags: TagValue[] }) {
  if (tags.length === 0) return <>No tags with enough ratings yet</>;
  return (
    <>
      {tags.map((t, i) => (
        <Fragment key={t.tag}>
          {i > 0 && " · "}
          <b>{capitalise(t.tag)}</b> {signed(t.value)}
        </Fragment>
      ))}
    </>
  );
}

export function Track({ value }: { value: number }) {
  return (
    <div className="track" aria-hidden="true">
      <i className={value < 0 ? "n" : undefined} style={barStyle(value)} data-testid="bar" />
    </div>
  );
}

/** One centre-line bar per namespace, as on the card back. */
export function NamespaceBar({ ns }: { ns: NamespaceContribution }) {
  return (
    <div className="ns">
      <div className="h">
        <span>{NAMESPACE_LABEL[ns.namespace]}</span>
        <b className={tone(ns.value)}>{signed(ns.value)}</b>
      </div>
      <Track value={ns.value} />
      <div className="why">
        <TagList tags={ns.tags} />
      </div>
    </div>
  );
}

/** The why-box row variant used in the desktop details panel. */
export function NamespaceRow({ ns }: { ns: NamespaceContribution }) {
  return (
    <div className="nsr">
      <span className="n">{NAMESPACE_LABEL[ns.namespace]}</span>
      <Track value={ns.value} />
      <span className={`v ${tone(ns.value)}`}>{signed(ns.value)}</span>
      <div className="t">
        <TagList tags={ns.tags} />
      </div>
    </div>
  );
}
