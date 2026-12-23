import { useState } from "react";
import Button from "../../../shared/forms/Button";
import FormError from "../../../shared/forms/FormError";
import Input from "../../../shared/forms/Input";
import SectionCard from "../../../shared/ui/SectionCard";
import Skeleton from "../../../shared/ui/Skeleton";
import { VerifiedBadge } from "../../../shared/ui/VerifiedBadge";
import { requestVerificationRequest } from "../../../features/communities/services/verification.service";
import { cooldownActive, useVerificationRequest } from "../../../features/communities/hooks/useVerificationRequest";
import { communityErrorMessage } from "../../../features/communities/utils/communityErrors";
import "./CommunityModeration.css";
import { intlLocale } from "../../../i18n/locale.js";
import { useTranslation } from "react-i18next";

const REASON_MAX = 1000;
const LINK_MAX = 300;
const WEB_LINK = /^https?:\/\/\S+$/i;

const formatDate = (iso) =>
  new Date(iso).toLocaleDateString(intlLocale(), { day: "numeric", month: "long", year: "numeric" });

/** Owner only: ask for the «Verificada» seal and follow the request (T33b). */
export default function CommunityVerification({ community }) {
  const { t } = useTranslation();
  const { request, setRequest, loading, error: loadError, reload } = useVerificationRequest(community.slug);
  const [reason, setReason] = useState("");
  const [link, setLink] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState("");
  const [sending, setSending] = useState(false);

  if (loading) return <Skeleton width="100%" height="6rem" />;
  if (loadError) {
    return (
      <>
        <FormError message={loadError} />
        <Button variant="ghost" onClick={reload}>{t("offline.retry")}</Button>
      </>
    );
  }

  if (community.verified) {
    return (
      <SectionCard>
        <p className="moderation-verified-state">
          <VerifiedBadge /> {t("moderation.verification.verified")}
        </p>
        <p className="moderation-note">
          {t("moderation.verification.verifiedNote")}
        </p>
      </SectionCard>
    );
  }

  if (request?.status === "PENDING") {
    return (
      <SectionCard title={t("communitySettings.verificationState.pending")}>
        <p className="moderation-note">
          {t("moderation.verification.received", { date: formatDate(request.createdAt) })}
        </p>
        <p className="moderation-quote">{request.reason}</p>
        {request.link && <p className="moderation-quote">{request.link}</p>}
      </SectionCard>
    );
  }

  const blocked = cooldownActive(request);
  const rejected = request?.status === "REJECTED";

  const validate = () => {
    const errors = {};
    if (!reason.trim()) errors.reason = t("moderation.verification.reasonRequired");
    else if (reason.trim().length > REASON_MAX) errors.reason = t("moderation.verification.reasonMax", { max: REASON_MAX });
    if (link.trim() && !WEB_LINK.test(link.trim())) errors.link = t("moderation.verification.linkInvalid");
    return errors;
  };

  const submit = async (event) => {
    event.preventDefault();
    if (sending) return;
    const errors = validate();
    setFieldErrors(errors);
    setFormError("");
    if (Object.keys(errors).length > 0) return;
    setSending(true);
    try {
      setRequest(await requestVerificationRequest(community.slug, { reason, link }));
    } catch (err) {
      setFormError(communityErrorMessage(err, t("moderation.verification.sendError")));
    } finally {
      setSending(false);
    }
  };

  return (
    <div className="moderation-form">
      {rejected && (
        <SectionCard title={t("moderation.verification.rejected")}>
          {request.resolutionNote && <p className="moderation-quote">{request.resolutionNote}</p>}
          {blocked && (
            <p className="moderation-note">{t("moderation.verification.again", { date: formatDate(request.canRequestAgainAt) })}</p>
          )}
        </SectionCard>
      )}

      {!blocked && (
        <form className="moderation-form" onSubmit={submit} noValidate>
          <SectionCard title={t("moderation.verification.request")}>
            <p className="moderation-note">
              {t("moderation.verification.requestHint")}
            </p>
            <Input
              as="textarea"
              id="verification-reason"
              label={t("moderation.verification.reason")}
              rows="4"
              value={reason}
              maxLength={REASON_MAX}
              error={fieldErrors.reason}
              onChange={(e) => setReason(e.target.value)}
              disabled={sending}
            />
            <Input
              id="verification-link"
              label={t("moderation.verification.link")}
              type="url"
              inputMode="url"
              autoComplete="url"
              autoCapitalize="none"
              value={link}
              maxLength={LINK_MAX}
              error={fieldErrors.link}
              onChange={(e) => setLink(e.target.value)}
              disabled={sending}
            />
            <p className="moderation-note">{t("moderation.verification.linkHint")}</p>
          </SectionCard>
          <FormError message={formError} />
          <Button type="submit" loading={sending}>{t("moderation.verification.send")}</Button>
        </form>
      )}
    </div>
  );
}
