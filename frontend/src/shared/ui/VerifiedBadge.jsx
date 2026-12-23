import { MdVerified } from "react-icons/md";
import { useTranslation } from "react-i18next";
import "./VerifiedBadge.css";

// verified.community / verified.account. T77 (D-077): una cuenta verificada lleva el mismo ✓ que una comunidad, con el nombre del sello.

/**
 * Sello «Verificada» (T33 en comunidades, T77 en cuentas): sello festoneado con check (la forma lo distingue, no solo el color)
 * con nombre accesible. Sin tooltip: la explicación va como texto en la cabecera de la comunidad.
 */
export function VerifiedBadge({ className = "", label }) {
  const { t } = useTranslation();
  return (
    <MdVerified
      role="img"
      aria-label={label ?? t("verified.community")}
      className={["verified-badge", className].filter(Boolean).join(" ")}
    />
  );
}

function VerifiedName({ name, verified, className, label }) {
  return (
    <span className={["community-name", className].filter(Boolean).join(" ")}>
      <span className="community-name__text">{name}</span>
      {verified && <VerifiedBadge label={label} />}
    </span>
  );
}

/** Nombre de una usuaria con su ✓ si su cuenta está verificada (T77). Mismas reglas que `CommunityName`. */
export function UserName({ name, verified = false, className = "" }) {
  const { t } = useTranslation();
  return <VerifiedName name={name} verified={verified} className={className} label={t("verified.account")} />;
}

/**
 * Nombre de una comunidad con su sello a la derecha. El nombre se recorta con «…» y el sello nunca:
 * se pasa `className` con los estilos de texto de la fila (fuente, color).
 */
export default function CommunityName({ name, verified = false, className = "" }) {
  return <VerifiedName name={name} verified={verified} className={className} />;
}
