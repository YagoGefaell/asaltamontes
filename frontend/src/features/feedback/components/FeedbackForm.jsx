import { useState } from "react";
import { useTranslation } from "react-i18next";
import i18n from "../../../i18n/index.js";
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
      ? i18n.t("feedback.tooManyWait", { wait })
      : i18n.t("feedback.tooMany");
  }
  if (error?.code === "NETWORK_ERROR" || error?.code === "TIMEOUT") return i18n.t("feedback.offline");
  return error?.message || i18n.t("feedback.error");
}

/** «Enviar feedback» (T25d, pantalla propia desde T29z). `pageUrl` is the screen the feedback is about. */
export default function FeedbackForm({ onDone, pageUrl }) {
  const { t } = useTranslation();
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
        <p className="feedback-form__text">{t("feedback.thanks")}</p>
        <Button variant="secondary" onClick={onDone}>{t("feedback.close")}</Button>
      </div>
    );
  }

  return (
    <form className="feedback-form" onSubmit={submit}>
      <Input
        as="select"
        id="feedback-category"
        label={t("feedback.category")}
        value={category}
        onChange={(e) => setCategory(e.target.value)}
      >
        <option value="" disabled>{t("feedback.choose")}</option>
        {FEEDBACK_CATEGORIES.map((value) => <option key={value} value={value}>{t(`feedback.categories.${value}`)}</option>)}
      </Input>
      <Input
        as="textarea"
        id="feedback-message"
        label={t("feedback.message")}
        rows={5}
        maxLength={FEEDBACK_MAX}
        value={message}
        onChange={(e) => setMessage(e.target.value)}
      />
      <p className="feedback-form__note">
        {t("feedback.note")}
      </p>
      <FormError message={error} />
      <Button type="submit" variant="primary" loading={sending} disabled={!ready}>{t("feedback.send")}</Button>
    </form>
  );
}
