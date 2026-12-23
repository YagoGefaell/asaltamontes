import { useEffect, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import Button from "../../shared/forms/Button";
import FormError from "../../shared/forms/FormError";
import Input from "../../shared/forms/Input";
import BottomSheet from "../../shared/ui/BottomSheet";
import PageHeader from "../../shared/ui/PageHeader";
import { SettingsGroup } from "../../shared/ui/SettingsRows";
import PostPhotosPicker from "../../features/posts/components/PostPhotosPicker";
import { POST_BODY_MAX, createPostRequest } from "../../features/posts/services/posts.service";
import { getOrganizableCommunitiesRequest } from "../../features/communities/services/communities.service";
import "./PostCreate.css";
import useBack from "../../shared/hooks/useBack";
import i18n from "../../i18n/index.js";
import { useTranslation } from "react-i18next";

const PROFILE = "";

function submitError(error) {
  if (error.status === 429) {
    const minutes = error.retryAfter ? Math.ceil(error.retryAfter / 60) : null;
    return minutes ? i18n.t("postCreate.tooManyIn", { minutes }) : i18n.t("postCreate.tooMany");
  }
  if (error.code === "EMAIL_NOT_VERIFIED") return error.message;
  if (error.status === 403) return i18n.t("postCreate.forbidden");
  return error.message;
}

/**
 * Create a publication (T22b) on its own screen: photos first, then the text and, at the end, where it goes
 * (her profile or a community she moderates; T107). The destination row only shows when there is a choice.
 * `?community=<slug>` starts in that community, if she can publish there (BUG-220).
 */
export default function PostCreate() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const goBack = useBack("/home");
  const [searchParams] = useSearchParams();
  const fromLink = searchParams.get("community") ?? PROFILE;
  const [communities, setCommunities] = useState([]);
  const [loadingCommunities, setLoadingCommunities] = useState(true);
  const [chosen, setChosen] = useState(null); // null until she picks one in «Cambiar»
  const [body, setBody] = useState("");
  const [photos, setPhotos] = useState([]);
  const [uploading, setUploading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [bodyError, setBodyError] = useState("");
  const [destinationOpen, setDestinationOpen] = useState(false);

  // Only owner and moderators publish in a community (D-025)
  useEffect(() => {
    let active = true;
    getOrganizableCommunitiesRequest()
      .then((list) => active && setCommunities(list))
      .catch((loadError) => active && setError(loadError.message))
      .finally(() => active && setLoadingCommunities(false));
    return () => { active = false; };
  }, []);

  const linked = communities.some((community) => community.slug === fromLink) ? fromLink : PROFILE;
  const destination = chosen ?? linked;
  // Until her communities arrive the linked one is unknown: publishing now would send it to her profile
  const resolvingLink = fromLink !== PROFILE && loadingCommunities;
  const destinationName = communities.find((community) => community.slug === destination)?.name ?? t("postCreate.myProfile");

  const choose = (slug) => {
    setChosen(slug);
    setDestinationOpen(false);
  };

  const submit = async (event) => {
    event.preventDefault();
    const text = body.trim();
    if (!text) {
      setBodyError(t("postCreate.bodyRequired"));
      return;
    }
    setBodyError("");
    setError("");
    setSubmitting(true);
    try {
      const post = await createPostRequest({
        communitySlug: destination || null,
        body: text,
        mediaIds: photos.map((photo) => photo.mediaId),
      });
      navigate(`/posts/${post.id}`, { replace: true });
    } catch (requestError) {
      if (requestError.errors?.body) setBodyError(requestError.errors.body);
      else setError(submitError(requestError));
      setSubmitting(false);
    }
  };

  return (
    <div className="post-create">
      <PageHeader title={t("postCreate.title")} onBack={goBack} backLabel={t("events.back")} />
      <form className="post-create__form" onSubmit={submit} noValidate>
        <PostPhotosPicker photos={photos} onChange={setPhotos} onUploadingChange={setUploading} disabled={submitting} />
        <div>
          <Input
            as="textarea"
            id="post-body"
            aria-label={t("postCreate.text")}
            rows={6}
            maxLength={POST_BODY_MAX}
            placeholder={t("postCreate.placeholder")}
            value={body}
            error={bodyError}
            onChange={(e) => setBody(e.target.value)}
          />
          <p className="post-create__counter" aria-live="polite">{body.length}/{POST_BODY_MAX}</p>
        </div>
        {communities.length > 0 && (
          <p className="post-create__destination">
            <span>{t("postCreate.postingIn")} <strong>{destinationName}</strong></span>
            <button type="button" className="post-create__change" onClick={() => setDestinationOpen(true)} disabled={submitting}>
              {t("eventForm.change")}
            </button>
          </p>
        )}
        <FormError message={error} />
        <Button type="submit" variant="primary" loading={submitting} disabled={submitting || uploading || resolvingLink}>{t("eventForm.publish")}</Button>
      </form>
      <BottomSheet open={destinationOpen} title={t("postCreate.postIn")} onClose={() => setDestinationOpen(false)}>
        <SettingsGroup>
          {[{ slug: PROFILE, name: t("postCreate.myProfile") }, ...communities].map((option) => (
            <li key={option.slug}>
              <label className="settings-row post-create__option">
                <span className="settings-row__text">{option.name}</span>
                <input type="radio" name="post-destination" checked={destination === option.slug} onChange={() => choose(option.slug)} />
              </label>
            </li>
          ))}
        </SettingsGroup>
      </BottomSheet>
    </div>
  );
}
