import { LEGAL_DOCUMENTS, LEGAL_ORDER } from "../../features/legal/legalDocuments";
import { SettingsGroup, SettingsLink } from "../../shared/ui/SettingsRows";
import "./SettingsMenu.css";

/** Ajustes → Legal y normas (T118): the four legal texts, each to its own page. */
export default function LegalSettings() {
  return (
    <div className="settings-menu">
      <SettingsGroup>
        {LEGAL_ORDER.map((slug) => (
          <SettingsLink key={slug} to={`/legal/${slug}`} label={LEGAL_DOCUMENTS[slug].title} />
        ))}
      </SettingsGroup>
    </div>
  );
}
