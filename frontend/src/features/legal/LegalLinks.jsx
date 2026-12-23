import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { LEGAL_ORDER } from "./legalDocuments.js";
import "./Legal.css";

/** Footer with the links to the four legal pages. The access screens are flex columns, so it sits at the very bottom. */
export default function LegalLinks() {
  const { t } = useTranslation();
  return (
    <footer className="legal-footer">
      <nav className="legal-links" aria-label={t("legal.footer")}>
        {LEGAL_ORDER.map((slug) => (
          <Link key={slug} to={`/legal/${slug}`}>{t(`legal.links.${slug}`)}</Link>
        ))}
      </nav>
    </footer>
  );
}
