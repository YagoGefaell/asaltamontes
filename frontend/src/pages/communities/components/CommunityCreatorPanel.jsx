import { useCallback, useEffect, useState } from "react";
import { FaMountain } from "react-icons/fa";
import Button from "../../../shared/forms/Button.jsx";
import FormError from "../../../shared/forms/FormError.jsx";
import Input from "../../../shared/forms/Input.jsx";
import SectionCard from "../../../shared/ui/SectionCard.jsx";
import ImageUploader from "../../../shared/ui/ImageUploader.jsx";
import PageHeader from "../../../shared/ui/PageHeader.jsx";
import Skeleton from "../../../shared/ui/Skeleton.jsx";
import { MEDIA_PURPOSE } from "../../../features/media/services/media.service.js";
import { getZoneCommunitiesRequest } from "../../../features/communities/services/zones.service.js";
import ZonePicker from "./ZonePicker.jsx";
import ZoneCommunities from "./ZoneCommunities.jsx";

/**
 * T82 (D-064.3): the communities already in the zone. `null` while they load; a failure counts as none, so it never
 * blocks creating one.
 */
function useZoneCommunities(zone) {
  const [state, setState] = useState({ zone: "", items: [] });
  useEffect(() => {
    if (!zone) return undefined;
    let active = true;
    getZoneCommunitiesRequest(zone)
      .then((items) => active && setState({ zone, items }))
      .catch(() => active && setState({ zone, items: [] }));
    return () => {
      active = false;
    };
  }, [zone]);
  return !zone ? [] : state.zone === zone ? state.items : null;
}

const CommunityCreatorPanel = ({
  creatingCommunity,
  onClose,
  onSubmitCommunity,
}) => {
  const [communityName, setCommunityName] = useState("");
  const [communityDescription, setCommunityDescription] = useState("");
  const [communityImageUrl, setCommunityImageUrl] = useState("");
  const [coverMediaId, setCoverMediaId] = useState(null);
  const [createCommunityError, setCreateCommunityError] = useState(null);
  const [uploadingImage, setUploadingImage] = useState(false);
  // T82: first the zone; if it already has communities, they are offered before the form
  const [zone, setZone] = useState("");
  const [createAnyway, setCreateAnyway] = useState(false);
  const zoneCommunities = useZoneCommunities(zone);
  const showForm = Boolean(zone) && zoneCommunities !== null && (zoneCommunities.length === 0 || createAnyway);

  const resetState = () => {
    setCommunityName("");
    setCommunityDescription("");
    setCommunityImageUrl("");
    setCoverMediaId(null);
    setCreateCommunityError(null);
  };

  const handleClose = useCallback(() => {
    if (creatingCommunity) return;
    resetState();
    onClose();
  }, [creatingCommunity, onClose]);

  const handleSubmit = useCallback(
    async (event) => {
      event.preventDefault();

      if (creatingCommunity || uploadingImage) return;

      if (!zone) {
        setCreateCommunityError("Elige la zona de la comunidad.");
        return;
      }

      if (!communityName.trim()) {
        setCreateCommunityError("El nombre de la comunidad es requerido.");
        return;
      }

      setCreateCommunityError(null);

      try {
        await onSubmitCommunity({
          name: communityName.trim(),
          description: communityDescription.trim() || null,
          coverMediaId,
          zone,
        });
      } catch (error) {
        setCreateCommunityError(error?.message || "No se pudo crear la comunidad");
      }
    },
    [
      creatingCommunity,
      uploadingImage,
      communityName,
      communityDescription,
      coverMediaId,
      zone,
      onSubmitCommunity,
    ]
  );

  return (
    <div className="community-creator-page" aria-label="Crear comunidad">
      <PageHeader title="Crear comunidad" onBack={handleClose} backDisabled={creatingCommunity} backLabel="Volver" />

      <div className="community-creator-zone">
        <SectionCard>
          <ZonePicker value={zone} disabled={creatingCommunity}
            onChange={(slug) => { setZone(slug); setCreateAnyway(false); }} />
        </SectionCard>

        {zone && zoneCommunities === null && (
          <div aria-label="Buscando comunidades de la zona">
            <Skeleton width="60%" height="1rem" />
          </div>
        )}
        {zoneCommunities?.length > 0 && !createAnyway && (
          <ZoneCommunities communities={zoneCommunities} onCreateAnyway={() => setCreateAnyway(true)} />
        )}
      </div>

      {showForm && (
      <form className="community-creator-form" onSubmit={handleSubmit}>
        <ImageUploader
          value={communityImageUrl}
          onChange={(url, mediaId) => {
            setCommunityImageUrl(url);
            setCoverMediaId(mediaId || null);
          }}
          onUploadingChange={setUploadingImage}
          purpose={MEDIA_PURPOSE.COMMUNITY_COVER}
          label="Imagen de la comunidad"
          chooseLabel="Elegir imagen"
          changeLabel="Cambiar imagen"
          disabled={creatingCommunity}
          tapToChoose
          emptyIcon={<FaMountain />}
        />

        <SectionCard>
          <Input
            id="community-name-input"
            label="Nombre de la comunidad"
            value={communityName}
            onChange={(event) => setCommunityName(event.target.value)}
            maxLength={80}
            disabled={creatingCommunity}
            placeholder="Ej.: Trail Girls Madrid"
            autoFocus
          />
          <Input
            as="textarea"
            id="community-description-input"
            label="Descripción (opcional)"
            value={communityDescription}
            onChange={(event) => setCommunityDescription(event.target.value)}
            maxLength={500}
            disabled={creatingCommunity}
            placeholder="Cuéntanos de qué va la comunidad…"
            rows="4"
          />
        </SectionCard>


        <FormError message={createCommunityError} />

        <Button type="submit" loading={creatingCommunity} disabled={uploadingImage}>
          Crear comunidad
        </Button>
      </form>
      )}
    </div>
  );
};

export default CommunityCreatorPanel;
