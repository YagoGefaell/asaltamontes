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
import ZonePicker from "../components/ZonePicker";
import "./CommunityModeration.css";

const orNull = (text) => text.trim() || null;

/**
 * Edit name, description, place, cover and (owner only) visibility and who sees its events (T94, D-075). Only the
 * changed fields are sent (D-020).
 */
export default function CommunityEditForm({ community, onSaved }) {
  const isOwner = community.role === "OWNER";
  const [name, setName] = useState(community.name || "");
  const [description, setDescription] = useState(community.description || "");
  const [city, setCity] = useState(community.city || "");
  const [province, setProvince] = useState(community.province || "");
  // T82: any captain moves it to another zone; it cannot go back to none
  const [zone, setZone] = useState(community.zone?.slug || "");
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
      setError("El nombre de la comunidad es obligatorio.");
      return;
    }
    const changes = {};
    if (name.trim() !== community.name) changes.name = name.trim();
    if (orNull(description) !== (community.description || null)) changes.description = orNull(description);
    if (orNull(city) !== (community.city || null)) changes.city = orNull(city);
    if (orNull(province) !== (community.province || null)) changes.province = orNull(province);
    if (zone && zone !== (community.zone?.slug || "")) changes.zone = zone;
    if (isOwner && visibility !== community.visibility) changes.visibility = visibility;
    if (isOwner && eventVisibility !== (community.eventVisibility || "PUBLIC")) changes.eventVisibility = eventVisibility;
    if (isOwner && membersOpenEvents !== Boolean(community.membersOpenEvents)) changes.membersOpenEvents = membersOpenEvents;
    if (coverMediaId) changes.coverMediaId = coverMediaId;
    if (Object.keys(changes).length === 0) {
      setError("No has cambiado nada.");
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const updated = await updateCommunityRequest(community.id, changes);
      setCoverMediaId(null);
      onSaved?.(updated);
    } catch (err) {
      setError(err.status === 409 ? "Ya existe otra comunidad con ese nombre." : communityErrorMessage(err));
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
        label="Imagen de la comunidad"
        chooseLabel="Elegir imagen"
        changeLabel="Cambiar imagen"
        tapToChoose
        emptyIcon={<FaMountain />}
        disabled={saving}
      />

      <SectionCard title="Datos de la comunidad">
        <Input
          id="community-edit-name"
          label="Nombre"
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
          label="Descripción"
          rows="4"
          value={description}
          maxLength={500}
          onChange={(e) => setDescription(e.target.value)}
          disabled={saving}
        />
        <ZonePicker id="community-edit-zone" value={zone} onChange={setZone} disabled={saving} current={community.zone} />
        {!community.zone && <p className="moderation-hint">Sin zona no sale en las recomendaciones.</p>}
        <div className="moderation-row-fields">
          <Input id="community-edit-city" label="Ciudad" value={city} maxLength={80}
            onChange={(e) => setCity(e.target.value)} disabled={saving} />
          <Input id="community-edit-province" label="Provincia" value={province} maxLength={80}
            onChange={(e) => setProvince(e.target.value)} disabled={saving} />
        </div>
      </SectionCard>

      <SectionCard title="Visibilidad">
        <Input
          as="select"
          id="community-edit-visibility"
          label="Quién puede unirse"
          value={visibility}
          onChange={(e) => setVisibility(e.target.value)}
          disabled={saving || !isOwner}
        >
          <option value="PUBLIC">Pública: cualquiera puede unirse</option>
          <option value="PRIVATE">Privada: hay que solicitar el acceso</option>
        </Input>
        <Input
          as="select"
          id="community-edit-event-visibility"
          label="Quién ve sus quedadas"
          value={eventVisibility}
          onChange={(e) => setEventVisibility(e.target.value)}
          disabled={saving || !isOwner}
        >
          <option value="PUBLIC">Todas las usuarias</option>
          <option value="COMMUNITY">Solo sus miembros</option>
        </Input>
        {isOwner && eventVisibility !== (community.eventVisibility || "PUBLIC") && (
          <p className="moderation-hint">También cambia las ya programadas.</p>
        )}
        {/* T95: with members-only events, who may open one to everyone */}
        {eventVisibility === "COMMUNITY" && (
          <Input
            as="select"
            id="community-edit-members-open"
            label="Quién puede abrir una quedada a todas"
            value={membersOpenEvents ? "MEMBERS" : "CAPTAINS"}
            onChange={(e) => setMembersOpenEvents(e.target.value === "MEMBERS")}
            disabled={saving || !isOwner}
          >
            <option value="CAPTAINS">Solo las capitanas</option>
            <option value="MEMBERS">Cualquier miembro</option>
          </Input>
        )}
        {!isOwner && <p className="moderation-hint">Solo la propietaria puede cambiar la visibilidad.</p>}
        {isOwner && visibility === "PRIVATE" && (
          <p className="moderation-hint">
            Quien no sea miembro solo verá el nombre, la imagen, la descripción y el número de miembros.
          </p>
        )}
      </SectionCard>

      <FormError message={error} />
      <Button type="submit" loading={saving} disabled={uploading}>Guardar cambios</Button>
    </form>
  );
}
