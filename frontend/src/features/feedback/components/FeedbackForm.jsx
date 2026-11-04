import { useState } from "react";
import Button from "../../../shared/forms/Button";
import FormError from "../../../shared/forms/FormError";
import Input from "../../../shared/forms/Input";
import { formatWait } from "../../communities/utils/communityErrors";
import { FEEDBACK_CATEGORIES, FEEDBACK_MAX, sendFeedbackRequest } from "../services/feedback.service";
import "./FeedbackForm.css";

function feedbackErrorMessage(error) {
  if (error?.status === 429) {
    const wait = formatWait(error.retryAfter);
    return wait
      ? `Has enviado muchos comentarios hoy. Podrás enviar otro en ${wait}.`
      : "Has enviado muchos comentarios hoy. Inténtalo de nuevo más tarde.";
  }
  if (error?.code === "NETWORK_ERROR" || error?.code === "TIMEOUT") return "Sin conexión con el servidor. Inténtalo de nuevo.";
  return error?.message || "No se ha podido enviar el comentario.";
}

/** «Enviar feedback» (T25d, pantalla propia desde T29z). `pageUrl` is the screen the feedback is about. */
export default function FeedbackForm({ onDone, pageUrl }) {
  const [category, setCategory] = useState("");
  const [message, setMessage] = useState("");
  const [sending, setSending] = useState(false);
  const [error, setError] = useState("");
  const [sent, setSent] = useState(false);

  const ready = Boolean(category) && message.trim().length > 0;

  const submit = async (event) => {
    event.preventDefault();
    if (!ready || sending) return;
    setSending(true);
    setError("");
    try {
      await sendFeedbackRequest({ category, message, pageUrl });
      setSent(true);
    } catch (requestError) {
      setError(feedbackErrorMessage(requestError));
    } finally {
      setSending(false);
    }
  };

  if (sent) {
    return (
      <div className="feedback-form">
        <p className="feedback-form__text">Gracias. Hemos recibido tu comentario y lo leeremos.</p>
        <Button variant="secondary" onClick={onDone}>Cerrar</Button>
      </div>
    );
  }

  return (
    <form className="feedback-form" onSubmit={submit}>
      <Input
        as="select"
        id="feedback-category"
        label="¿Sobre qué quieres escribirnos?"
        value={category}
        onChange={(e) => setCategory(e.target.value)}
      >
        <option value="" disabled>Elige una opción</option>
        {FEEDBACK_CATEGORIES.map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
      </Input>
      <Input
        as="textarea"
        id="feedback-message"
        label="Cuéntanos"
        rows={5}
        maxLength={FEEDBACK_MAX}
        value={message}
        onChange={(e) => setMessage(e.target.value)}
      />
      <p className="feedback-form__note">
        Guardamos tu texto, la pantalla en la que estabas y el tipo de dispositivo. Nada más.
      </p>
      <FormError message={error} />
      <Button type="submit" variant="primary" loading={sending} disabled={!ready}>Enviar</Button>
    </form>
  );
}
