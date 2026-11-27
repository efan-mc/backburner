import { Link } from "react-router";
import { Brand } from "../components/Brand";
import { Footer } from "../components/Footer";

export function Lost() {
  return (
    <div className="screen">
      <nav className="topnav" aria-label="Main">
        <Brand />
      </nav>
      <main className="lost">
        <div className="kicker">Nothing here</div>
        <h1>This list has expired or the link is wrong</h1>
        <p>Lists are deleted 30 days after their last visit. Upload your export again and you'll get a fresh link.</p>
        <Link to="/" className="primary">
          Upload an export
        </Link>
      </main>
      <Footer />
    </div>
  );
}
