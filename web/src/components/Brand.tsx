import { Link } from "react-router";

export function Brand() {
  return (
    <Link to="/" className="brand" aria-label="Backburner, home">
      Back<i>burner</i>
    </Link>
  );
}
