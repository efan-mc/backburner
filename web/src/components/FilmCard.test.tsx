import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { makeCard } from "../test/cards";
import { FilmCard } from "./FilmCard";

describe("FilmCard front", () => {
  it("shows title, year, runtime, director, the score strip and top tags", () => {
    const { container } = render(<FilmCard card={makeCard(107, { title: "Snatch" })} mode="tonight" flipped={false} />);
    const front = container.querySelector(".face.front") as HTMLElement;
    expect(within(front).getByRole("heading", { name: "Snatch" })).toBeInTheDocument();
    expect(front).toHaveTextContent("2000");
    expect(front).toHaveTextContent("1h 44m");
    expect(front).toHaveTextContent("Guy Ritchie");
    const score = front.querySelector(".score") as HTMLElement;
    expect(score).toHaveTextContent("For you4.2★");
    expect(score).toHaveTextContent("Audience3.8★");
    expect(score).toHaveTextContent("Taste+0.4");
    expect(within(score).getByTestId("taste-value")).toHaveClass("pos");
    expect([...front.querySelectorAll(".tag")].map((t) => t.textContent)).toEqual(["Heist", "Hitman", "Guy Ritchie"]);
    expect(front).not.toHaveAttribute("aria-hidden");
  });

  it("marks a negative taste red and hides missing fields", () => {
    const card = makeCard(5, { taste: -0.3, predicted: 3.5, runtimeMinutes: null, year: null, director: null, topTags: [] });
    const { container } = render(<FilmCard card={card} mode="tonight" flipped={false} />);
    expect(screen.getByTestId("taste-value")).toHaveClass("neg");
    expect(screen.getByTestId("taste-value")).toHaveTextContent("−0.3");
    expect(container.querySelector(".meta")?.children).toHaveLength(0);
    expect(container.querySelector(".tags")).toBeNull();
    expect(container.querySelector(".pmark")).toBeNull();
  });

  it("labels backlog cards with when they were added", () => {
    const { container } = render(<FilmCard card={makeCard(1, { dateAdded: "2019-01-01" })} mode="backlog" flipped={false} />);
    expect(container.querySelector(".pmark")?.textContent).toMatch(/^Added \d+ years ago$/);
  });
});

describe("FilmCard back", () => {
  it("flipping shows the audience-first sentence, the sum and one bar per namespace in order", () => {
    const { container } = render(<FilmCard card={makeCard(107)} mode="tonight" flipped />);
    const back = screen.getByTestId("card-back");
    expect(back).not.toHaveAttribute("aria-hidden");
    expect(container.querySelector(".face.front")).toHaveAttribute("aria-hidden", "true");
    expect(back.querySelector(".lead")).toHaveTextContent(
      "TMDB rates it 7.8, which for you usually means 3.8★. Your taste adds +0.4.",
    );
    expect(back.querySelector(".eq")).toHaveTextContent("3.8 audience+0.4 taste=4.2★");
    const rows = [...back.querySelectorAll(".ns")];
    expect(rows.map((r) => r.querySelector(".h span")?.textContent)).toEqual(["Keywords", "Director", "Genre"]);
    expect(rows[0]).toHaveTextContent("Heist +0.6 · Hitman +0.5");
    expect(within(back).getAllByTestId("bar")).toHaveLength(3);
  });

  it("negative namespace values get the red bar and red number", () => {
    render(<FilmCard card={makeCard(107)} mode="tonight" flipped />);
    const back = screen.getByTestId("card-back");
    const genre = [...back.querySelectorAll(".ns")][2] as HTMLElement;
    const bar = within(genre).getByTestId("bar");
    expect(bar).toHaveClass("n");
    expect(bar.style.left).toBe("40%");
    expect(bar.style.width).toBe("10%");
    expect(genre.querySelector(".h b")).toHaveClass("neg");
    expect(genre).toHaveTextContent("Comedy −0.4");
    const kw = [...back.querySelectorAll(".ns")][0] as HTMLElement;
    expect(within(kw).getByTestId("bar")).not.toHaveClass("n");
    expect(within(kw).getByTestId("bar").style.left).toBe("50%");
  });

  it("says 'takes off' when taste is negative", () => {
    render(<FilmCard card={makeCard(1, { taste: -0.2, crowd: 3.5, predicted: 3.3 })} mode="tonight" flipped />);
    const back = screen.getByTestId("card-back");
    expect(back.querySelector(".lead")).toHaveTextContent("Your taste takes off −0.2.");
    expect(back.querySelector(".eq")).toHaveTextContent("3.5 audience−0.2 taste=3.3★");
    expect(back.querySelector(".lead b.neg")).not.toBeNull();
  });
});

describe("Because you rated (desktop back)", () => {
  it("lists up to three rated films with year, amber rating and shared tags, then the facts", () => {
    render(<FilmCard card={makeCard(107, { dateAdded: "2024-08-25", runtimeMinutes: 104 })} mode="tonight" flipped />);
    const desk = screen.getByTestId("back-desk");
    expect(within(desk).getByRole("heading", { name: "Because you rated" })).toBeInTheDocument();
    const rows = within(desk).getAllByRole("listitem");
    expect(rows).toHaveLength(3);
    expect(rows[0]).toHaveTextContent("Lock, Stock and Two Smoking Barrels1998★4.5");
    expect(rows[0]?.querySelector(".byr-r")).toHaveTextContent("★4.5");
    expect(rows[0]?.querySelector(".byr-tags")).toHaveTextContent("Guy Ritchie · Heist");
    expect(rows[2]?.querySelector(".byr-tags")).toBeNull();
    expect(desk).toHaveTextContent(/On your list \d+y( \d+m)?/);
    expect(desk).toHaveTextContent(/Ends around \d{2}:\d{2}/);
    expect(desk.querySelector(".ns")).toBeNull();
  });

  it("shows a quiet line when nothing rated links to it, and drops Ends around without a runtime", () => {
    render(<FilmCard card={makeCard(1, { becauseYouRated: [], runtimeMinutes: null })} mode="tonight" flipped />);
    const desk = screen.getByTestId("back-desk");
    expect(desk).toHaveTextContent("Nothing you've rated shares its strongest tags yet");
    expect(within(desk).queryByRole("list")).toBeNull();
    expect(desk).not.toHaveTextContent("Ends around");
    expect(screen.queryByTestId("because-line")).toBeNull();
  });

  it("phone back keeps the full why plus one compact line with the first two", () => {
    render(<FilmCard card={makeCard(107)} mode="tonight" flipped />);
    const line = screen.getByTestId("because-line");
    expect(line).toHaveTextContent("Because you rated Lock, Stock and Two Smoking Barrels ★4.5, RocknRolla ★4.0");
    expect(line).not.toHaveTextContent("The Gentlemen");
    expect(line).toHaveClass("byr-line", "back-phone");
    expect(screen.getByTestId("card-back").querySelector(".back-phone .lead")).not.toBeNull();
  });

  it("leaves the card front unchanged", () => {
    const { container } = render(<FilmCard card={makeCard(107)} mode="tonight" flipped={false} />);
    const front = container.querySelector(".face.front") as HTMLElement;
    expect(front).not.toHaveTextContent("Because you rated");
    expect(front.querySelector(".score")).not.toBeNull();
  });
});
