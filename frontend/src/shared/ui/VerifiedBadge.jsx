import { FaCheckCircle } from "react-icons/fa";
import "./VerifiedBadge.css";

/**
 * Sello «Verificada» de una comunidad (T33): icono de check (la forma lo distingue, no solo el color)
 * con nombre accesible. Sin tooltip: la explicación va como texto en la cabecera de la comunidad.
 */
export function VerifiedBadge({ className = "" }) {
  return (
    <FaCheckCircle
      role="img"
      aria-label="Comunidad verificada"
      className={["verified-badge", className].filter(Boolean).join(" ")}
    />
  );
}

/**
 * Nombre de una comunidad con su sello a la derecha. El nombre se recorta con «…» y el sello nunca:
 * se pasa `className` con los estilos de texto de la fila (fuente, color).
 */
export default function CommunityName({ name, verified = false, className = "" }) {
  return (
    <span className={["community-name", className].filter(Boolean).join(" ")}>
      <span className="community-name__text">{name}</span>
      {verified && <VerifiedBadge />}
    </span>
  );
}
