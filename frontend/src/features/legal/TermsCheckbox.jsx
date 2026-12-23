import { Trans } from "react-i18next";
import FormError from "../../shared/forms/FormError.jsx";
import "./Legal.css";

/**
 * Unticked checkbox that gates sign-up (email and Google). The links open in a new tab so the form keeps what she typed.
 */
export default function TermsCheckbox({ checked, onChange, error }) {
  // Trans fills each link with its text from the dictionary
  const link = (slug) => <a href={`/legal/${slug}`} target="_blank" rel="noopener noreferrer" />;

  return (
    <div className="terms-check">
      <label className="terms-check__label">
        <input
          type="checkbox"
          checked={checked}
          onChange={(e) => onChange(e.target.checked)}
          aria-invalid={error ? "true" : undefined}
        />
        <span>
          <Trans
            i18nKey="legal.terms"
            components={{ terms: link("terminos"), rules: link("normas"), privacy: link("privacidad") }}
          />
        </span>
      </label>
      <FormError message={error} />
    </div>
  );
}
