import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { SignalLine } from "./SignalLine";

describe("SignalLine", () => {
  it("COLD_START", () => {
    render(<SignalLine signal="COLD_START" />);
    expect(screen.getByText("No ratings yet — ranking by TMDB rating.")).toBeInTheDocument();
  });

  it("LOW_SIGNAL", () => {
    render(<SignalLine signal="LOW_SIGNAL" />);
    expect(
      screen.getByText("Your taste isn't adding much yet — these are mostly the audience's picks."),
    ).toBeInTheDocument();
  });

  it("NORMAL and null render nothing", () => {
    const { container, rerender } = render(<SignalLine signal="NORMAL" />);
    expect(container).toBeEmptyDOMElement();
    rerender(<SignalLine signal={null} />);
    expect(container).toBeEmptyDOMElement();
  });
});
