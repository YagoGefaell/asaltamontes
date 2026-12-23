import { useLocation, useNavigate } from "react-router-dom";
import Button from "../../shared/forms/Button";
import "./VerifyEmail.css";
import { intlLocale } from "../../i18n/locale.js";

function formatDate(iso) {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleDateString(intlLocale(), { day: "numeric", month: "long", year: "numeric" });
}

/** Farewell after asking to delete the account (T24c2). Public: the session is already closed. */
export default function AccountDeleted() {
  const navigate = useNavigate();
  const date = formatDate(useLocation().state?.scheduledFor);

  return (
    <div className="verify-email">
      <h1 className="verify-email__title">Hasta pronto</h1>
      <p className="verify-email__text">
        Tu cuenta se ha desactivado y ya no es visible para nadie.
        {date
          ? ` Se borrará para siempre el ${date}.`
          : " Se borrará para siempre pasados 14 días."}
      </p>
      <p className="verify-email__text">
        Si cambias de idea, inicia sesión antes de esa fecha y la recuperarás tal como la dejaste.
      </p>
      <Button onClick={() => navigate("/access", { replace: true })}>Volver al inicio</Button>
    </div>
  );
}
