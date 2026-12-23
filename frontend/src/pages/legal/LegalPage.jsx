import { Link, Navigate, useParams } from "react-router-dom";
import { useTranslation } from "react-i18next";
import useBack from "../../shared/hooks/useBack";
import PageHeader from "../../shared/ui/PageHeader.jsx";
import {
  LEGAL_DOCUMENTS,
  LEGAL_ORDER,
  TERMS_VERSION,
  UPDATED_AT,
} from "../../features/legal/legalDocuments.js";
import { INFO_DOCUMENTS } from "../../features/legal/infoDocuments.js";
import "./LegalPage.css";

/** Public legal page (/legal/:doc), also for the informative texts without version (T76). Works with or without a session. */
export default function LegalPage() {
  const { doc } = useParams();
  const { t } = useTranslation();
  const goBack = useBack("/");
  // D-084.4: the legal texts stay in Spanish; in another language one line says so (empty in Spanish)
  const onlySpanish = t("legal.onlySpanish");
  const info = Object.hasOwn(INFO_DOCUMENTS, doc) ? INFO_DOCUMENTS[doc] : null;
  const legalDoc = Object.hasOwn(LEGAL_DOCUMENTS, doc) ? LEGAL_DOCUMENTS[doc] : info;

  if (!legalDoc) return <Navigate to="/legal/terminos" replace />;

  return (
    <div className="legal-page">
      <PageHeader title={legalDoc.title} onBack={goBack} backLabel="Volver" />
      <main className="legal-page__content">
        {onlySpanish && <p className="legal-draft" role="note">{onlySpanish}</p>}
        {info ? (
          info.draft && <p className="legal-draft" role="note"><strong>{info.draft}</strong></p>
        ) : (
          <>
            <p className="legal-draft" role="note">
              <strong>BORRADOR — pendiente de revisión legal.</strong> Este texto es provisional y puede cambiar.
            </p>
            <p className="legal-page__meta">
              Versión {TERMS_VERSION} · Actualizado el {UPDATED_AT}
            </p>
          </>
        )}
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
