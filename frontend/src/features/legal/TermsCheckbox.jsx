import FormError from "../../shared/forms/FormError.jsx";
import "./Legal.css";

/**
 * Unticked checkbox that gates sign-up (email and Google). The links open in a new tab so the form keeps what she typed.
 */
export default function TermsCheckbox({ checked, onChange, error }) {
  const link = (slug, text) => (
    <a href={`/legal/${slug}`} target="_blank" rel="noopener noreferrer">{text}</a>
  );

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
          Tengo al menos 16 años y acepto los {link("terminos", "términos de uso")}, la{" "}
          {link("privacidad", "política de privacidad")} y las {link("normas", "normas de la comunidad")}.
        </span>
      </label>
      <FormError message={error} />
    </div>
  );
}
