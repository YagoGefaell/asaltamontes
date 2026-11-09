import { useState } from "react";
import BottomSheet from "../../shared/ui/BottomSheet.jsx";
import Button from "../../shared/forms/Button.jsx";
import TermsCheckbox from "./TermsCheckbox.jsx";
import "./Legal.css";

const TERMS_MESSAGE = "Acepta los términos para continuar con Google.";

/**
 * Hoja previa a abrir Google: las condiciones se aceptan aquí, una vez por dispositivo, en vez de depender
 * de la pantalla de registro. Se acepta antes porque el código de Google es de un solo uso (BUG-112).
 */
export default function GoogleTermsSheet({ open, onAccept, onClose }) {
  const [accepted, setAccepted] = useState(false);
  const [error, setError] = useState("");

  const handleContinue = () => {
    if (!accepted) {
      setError(TERMS_MESSAGE);
      return;
    }
    onAccept();
  };

  return (
    <BottomSheet
      open={open}
      title="Antes de continuar"
      onClose={onClose}
      footer={<Button type="button" onClick={handleContinue}>Continuar con Google</Button>}
    >
      <p className="google-terms__text">
        Si ya tienes cuenta, entrarás directamente. Si no, la crearemos con tu cuenta de Google.
      </p>
      <TermsCheckbox
        checked={accepted}
        onChange={(value) => {
          setAccepted(value);
          if (value) setError("");
        }}
        error={error}
      />
    </BottomSheet>
  );
}
