import { useState } from "react";
import { FaMountain } from "react-icons/fa";
import Button from "../../../shared/forms/Button";
import FormError from "../../../shared/forms/FormError";
import Input from "../../../shared/forms/Input";
import SectionCard from "../../../shared/ui/SectionCard";
import ImageUploader from "../../../shared/ui/ImageUploader";
import { MEDIA_PURPOSE } from "../../../features/media/services/media.service";
import { updateCommunityRequest } from "../../../features/communities/services/communities.service";
import { communityErrorMessage } from "../../../features/communities/utils/communityErrors";
import { toPlaceBody } from "../../../features/communities/services/places.service";
import CommunityPlacePicker from "../components/CommunityPlacePicker";
import "./CommunityModeration.css";
import { useTranslation } from "react-i18next";

const orNull = (text) => text.trim() || null;
const samePlace = (a, b) => Boolean(b) && a.name === b.name && a.latitude === b.latitude && a.longitude === b.longitude;

/**
 * Edit name, description, place, cover and (owner only) visibility and who sees its events (T94, D-075). Only the
 * changed fields are sent (D-020).
 */
export default function CommunityEditForm({ community, onSaved }) {
  const { t } = useTranslation();
  const isOwner = community.role === "OWNER";
  const [name, setName] = useState(community.name || "");
  const [description, setDescription] = useState(community.description || "");
  // D-081: any captain changes its town (the zone follows, in the backend); it cannot go back to none
  const [place, setPlace] = useState(community.place || null);
  const [visibility, setVisibility] = useState(community.visibility || "PUBLIC");
  const [eventVisibility, setEventVisibility] = useState(community.eventVisibility || "PUBLIC");
  const [membersOpenEvents, setMembersOpenEvents] = useState(Boolean(community.membersOpenEvents));
  const [imageUrl, setImageUrl] = useState(community.imageUrl || "");
  const [coverMediaId, setCoverMediaId] = useState(null);
  const [uploading, setUploading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (saving || uploading) return;
    if (!name.trim()) {
      setError(t("communityForm.nameRequiredDot"));
      return;
    }
    const changes = {};
    if (name.trim() !== community.name) changes.name = name.trim();
    if (orNull(description) !== (community.description || null)) changes.description = orNull(description);
    if (place && !samePlace(place, community.place)) changes.place = toPlaceBody(place);
    if (isOwner && visibility !== community.visibility) changes.visibility = visibility;
    if (isOwner && eventVisibility !== (community.eventVisibility || "PUBLIC")) changes.eventVisibility = eventVisibility;
    if (isOwner && membersOpenEvents !== Boolean(community.membersOpenEvents)) changes.membersOpenEvents = membersOpenEvents;
    if (coverMediaId) changes.coverMediaId = coverMediaId;
    if (Object.keys(changes).length === 0) {
      setError(t("communityForm.noChanges"));
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const updated = await updateCommunityRequest(community.id, changes);
      setCoverMediaId(null);
      onSaved?.(updated);
    } catch (err) {
      setError(err.status === 409 ? t("communityForm.nameTaken") : communityErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="moderation-form" onSubmit={handleSubmit}>
      <ImageUploader
        value={imageUrl}
        onChange={(url, mediaId) => {
          setImageUrl(url);
          setCoverMediaId(mediaId || null);
        }}
        onUploadingChange={setUploading}
        purpose={MEDIA_PURPOSE.COMMUNITY_COVER}
        label={t("communityForm.image")}
        chooseLabel={t("communityForm.chooseImage")}
        changeLabel={t("communityForm.changeImage")}
        tapToChoose
        emptyIcon={<FaMountain />}
        disabled={saving}
      />

      <SectionCard title={t("community.data")}>
        <Input
          id="community-edit-name"
          label={t("communityForm.nameShort")}
          value={name}
          maxLength={80}
          onChange={(e) => setName(e.target.value)}
          disabled={saving}
        />
        {community.verified && (
          <p className="moderation-note">Si cambias el nombre, la comunidad dejará de estar verificada.</p>
        )}
        <Input
          as="textarea"
          id="community-edit-description"
          label={t("eventForm.description")}
          rows="4"
          value={description}
          maxLength={500}
          onChange={(e) => setDescription(e.target.value)}
          disabled={saving}
        />
        <CommunityPlacePicker id="community-edit-place" value={place} onChange={setPlace} disabled={saving} />
        {!community.place && !community.zone && <p className="moderation-hint">Sin lugar no sale en las recomendaciones.</p>}
      </SectionCard>

      <SectionCard title={t("communityForm.visibility")}>
        <Input
          as="select"
          id="community-edit-visibility"
          label={t("communityForm.whoJoins")}
          value={visibility}
          onChange={(e) => setVisibility(e.target.value)}
          disabled={saving || !isOwner}
        >
          <option value="PUBLIC">{t("communityForm.public")}</option>
          <option value="PRIVATE">{t("communityForm.privateOption")}</option>
        </Input>
        <Input
          as="select"
          id="community-edit-event-visibility"
          label={t("communityForm.whoSeesEvents")}
          value={eventVisibility}
          onChange={(e) => setEventVisibility(e.target.value)}
          disabled={saving || !isOwner}
        >
          <option value="PUBLIC">{t("communityForm.everyone")}</option>
          <option value="COMMUNITY">{t("communityForm.onlyMembers")}</option>
        </Input>
        {isOwner && eventVisibility !== (community.eventVisibility || "PUBLIC") && (
          <p className="moderation-hint">También cambia las ya programadas.</p>
        )}
        {/* T95: with members-only events, who may open one to everyone */}
        {eventVisibility === "COMMUNITY" && (
          <Input
            as="select"
            id="community-edit-members-open"
            label={t("communityForm.whoOpens")}
            value={membersOpenEvents ? "MEMBERS" : "CAPTAINS"}
            onChange={(e) => setMembersOpenEvents(e.target.value === "MEMBERS")}
            disabled={saving || !isOwner}
          >
            <option value="CAPTAINS">{t("communityForm.captains")}</option>
            <option value="MEMBERS">{t("communityForm.anyMember")}</option>
          </Input>
        )}
        {!isOwner && <p className="moderation-hint">{t("communityForm.ownerOnly")}</p>}
        {isOwner && visibility === "PRIVATE" && (
          <p className="moderation-hint">
            {t("communityForm.privateHint")}
          </p>
        )}
      </SectionCard>

      <FormError message={error} />
      <Button type="submit" loading={saving} disabled={uploading}>{t("eventForm.save")}</Button>
    </form>
  );
}
