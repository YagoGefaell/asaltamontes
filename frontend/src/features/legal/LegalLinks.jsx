import { Link } from "react-router-dom";
import { LEGAL_ORDER } from "./legalDocuments.js";
import "./Legal.css";

const SHORT = { terminos: "Términos", privacidad: "Privacidad", cookies: "Cookies", normas: "Normas" };

/** Footer with the links to the four legal pages. The access screens are flex columns, so it sits at the very bottom. */
export default function LegalLinks() {
  return (
    <footer className="legal-footer">
      <nav className="legal-links" aria-label="Información legal">
        {LEGAL_ORDER.map((slug) => (
          <Link key={slug} to={`/legal/${slug}`}>{SHORT[slug]}</Link>
        ))}
      </nav>
    </footer>
  );
}
