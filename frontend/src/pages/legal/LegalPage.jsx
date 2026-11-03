import { Link, Navigate, useNavigate, useParams } from "react-router-dom";
import PageHeader from "../../shared/ui/PageHeader.jsx";
import {
  LEGAL_DOCUMENTS,
  LEGAL_ORDER,
  TERMS_VERSION,
  UPDATED_AT,
} from "../../features/legal/legalDocuments.js";
import "./LegalPage.css";

/** Public legal page (/legal/:doc). Works with or without a session. */
export default function LegalPage() {
  const { doc } = useParams();
  const navigate = useNavigate();
  const legalDoc = Object.hasOwn(LEGAL_DOCUMENTS, doc) ? LEGAL_DOCUMENTS[doc] : null;

  if (!legalDoc) return <Navigate to="/legal/terminos" replace />;

  // Back to where she came from; opened in a new tab (no history) it goes home
  const goBack = () => (window.history.length > 1 ? navigate(-1) : navigate("/"));

  return (
    <div className="legal-page">
      <PageHeader title={legalDoc.title} onBack={goBack} backLabel="Volver" />
      <main className="legal-page__content">
        <p className="legal-draft" role="note">
          <strong>BORRADOR — pendiente de revisión legal.</strong> Este texto es provisional y puede cambiar.
        </p>
        <p className="legal-page__meta">
          Versión {TERMS_VERSION} · Actualizado el {UPDATED_AT}
        </p>
        <p className="legal-page__summary">{legalDoc.summary}</p>

        {legalDoc.sections.map((section) => (
          <section key={section.title} className="legal-section">
            <h2>{section.title}</h2>
            {section.paragraphs?.map((text) => <p key={text}>{text}</p>)}
            {section.items && (
              <ul>
                {section.items.map((text) => <li key={text}>{text}</li>)}
              </ul>
            )}
          </section>
        ))}

        <nav className="legal-page__others" aria-label="Otros textos legales">
          {LEGAL_ORDER.filter((slug) => slug !== doc).map((slug) => (
            <Link key={slug} to={`/legal/${slug}`} replace>{LEGAL_DOCUMENTS[slug].title}</Link>
          ))}
        </nav>
      </main>
    </div>
  );
}
