import { Link } from "react-router-dom";
import { LEGAL_ORDER } from "./legalDocuments.js";
import "./Legal.css";

const SHORT = { terminos: "Términos", privacidad: "Privacidad", cookies: "Cookies", normas: "Normas" };

/** Row of links to the four legal pages, for the foot of the access screens. */
export default function LegalLinks() {
  return (
    <nav className="legal-links" aria-label="Información legal">
      {LEGAL_ORDER.map((slug) => (
        <Link key={slug} to={`/legal/${slug}`}>{SHORT[slug]}</Link>
      ))}
    </nav>
  );
}
