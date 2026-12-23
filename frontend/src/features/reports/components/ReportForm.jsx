import { useState } from "react";
import Button from "../../../shared/forms/Button";
import FormError from "../../../shared/forms/FormError";
import Input from "../../../shared/forms/Input";
import { formatWait } from "../../communities/utils/communityErrors";
import { createReportRequest, REPORT_DETAILS_MAX, REPORT_REASONS } from "../services/reports.service";
import "./ReportForm.css";
import i18n from "../../../i18n/index.js";
import { useTranslation } from "react-i18next";

function reportErrorMessage(error) {
  // 409 covers two cases with their own text: a report still open and one dismissed a few days ago (BUG-210)
  if (error?.status === 409) return error.message || i18n.t("report.already");
  if (error?.status === 404) return i18n.t("report.gone");
  if (error?.status === 429) {
    const wait = formatWait(error.retryAfter);
    return wait
      ? i18n.t("report.tooManyWait", { wait })
      : i18n.t("report.tooMany");
  }
  if (error?.code === "NETWORK_ERROR" || error?.code === "TIMEOUT") return i18n.t("communityErrors.offline");
  return error?.message || i18n.t("report.error");
}

/**
 * Report form (T23b2), the content of the `/report` screen. Errors stay in the form; once sent it says so
 * and offers «Cerrar» (`onDone`). Nothing is said about the reported account.
 */
export default function ReportForm({ targetType, target, onDone }) {
  const { t } = useTranslation();
  const [reason, setReason] = useState("");
  const [details, setDetails] = useState("");
  const [sending, setSending] = useState(false);
  const [error, setError] = useState("");
  const [sent, setSent] = useState(false);

  const detailsMissing = reason === "OTHER" && !details.trim();

  const submit = async (event) => {
    event.preventDefault();
    if (!reason || detailsMissing || sending) return;
    setSending(true);
    setError("");
    try {
      await createReportRequest({ targetType, target, reason, details });
      setSent(true);
    } catch (requestError) {
      setError(reportErrorMessage(requestError));
    } finally {
      setSending(false);
    }
  };

  return sent ? (
    <div className="report-form">
      <p className="report-form__text">{t("report.thanks")}</p>
      <Button variant="secondary" onClick={onDone}>{t("report.close")}</Button>
    </div>
  ) : (
    <form className="report-form" onSubmit={submit}>
      <Input
        as="select"
        id="report-reason"
        label={t("moderation.verification.reason")}
        value={reason}
        onChange={(e) => setReason(e.target.value)}
      >
        <option value="" disabled>{t("report.choose")}</option>
        {REPORT_REASONS.map(({ value }) => <option key={value} value={value}>{t(`report.reasons.${value}`)}</option>)}
      </Input>
      <Input
        as="textarea"
        id="report-details"
        label={reason === "OTHER" ? t("report.whatHappened") : t("report.details")}
        rows={4}
        maxLength={REPORT_DETAILS_MAX}
        value={details}
        onChange={(e) => setDetails(e.target.value)}
      />
      <FormError message={error} />
      <Button type="submit" variant="primary" loading={sending} disabled={!reason || detailsMissing}>{t("report.send")}</Button>
    </form>
  );
}
