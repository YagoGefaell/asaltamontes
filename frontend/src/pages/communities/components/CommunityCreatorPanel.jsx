import { useEffect, useState } from "react";
import { FaMountain } from "react-icons/fa";
import Button from "../../../shared/forms/Button.jsx";
import FormError from "../../../shared/forms/FormError.jsx";
import Input from "../../../shared/forms/Input.jsx";
import SectionCard from "../../../shared/ui/SectionCard.jsx";
import ImageUploader from "../../../shared/ui/ImageUploader.jsx";
import PageHeader from "../../../shared/ui/PageHeader.jsx";
import Skeleton from "../../../shared/ui/Skeleton.jsx";
import { MEDIA_PURPOSE } from "../../../features/media/services/media.service.js";
import { getNearbyCommunitiesRequest, toPlaceBody } from "../../../features/communities/services/places.service.js";
import CommunityPlacePicker from "./CommunityPlacePicker.jsx";
import NearbyCommunities from "./NearbyCommunities.jsx";

/**
 * D-064.3, D-081: the communities near the place she picked. `null` while they load; a failure counts as none, so it
 * never stands in the way of creating one.
 */
function useNearbyCommunities(place) {
  const key = place ? `${place.latitude},${place.longitude}` : "";
  const [state, setState] = useState({ key: "", items: [] });
  useEffect(() => {
    if (!place) return undefined;
    let active = true;
    getNearbyCommunitiesRequest(place)
      .then((items) => active && setState({ key, items }))
      .catch(() => active && setState({ key, items: [] }));
    return () => {
      active = false;
    };
    // The key says when the place is another one
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);
  return !place ? [] : state.key === key ? state.items : null;
}

/**
 * Create a community in two screens (D-081): first its face (photo, name, description), then its place with the
 * communities already near it. Going back to the first keeps what she wrote.
 */
const CommunityCreatorPanel = ({
  creatingCommunity,
  onClose,
  onSubmitCommunity,
}) => {
  const [step, setStep] = useState(1);
  const [communityName, setCommunityName] = useState("");
  const [communityDescription, setCommunityDescription] = useState("");
  const [communityImageUrl, setCommunityImageUrl] = useState("");
  const [coverMediaId, setCoverMediaId] = useState(null);
  const [place, setPlace] = useState(null);
  const [error, setError] = useState(null);
  const [uploadingImage, setUploadingImage] = useState(false);
  const nearby = useNearbyCommunities(place);

  const handleBack = () => {
    if (creatingCommunity) return;
    if (step === 2) {
      setError(null);
      setStep(1);
      return;
    }
    onClose();
  };

  const handleContinue = (event) => {
    event.preventDefault();
    if (uploadingImage) return;
    if (!communityName.trim()) {
      setError("El nombre de la comunidad es requerido.");
      return;
    }
    setError(null);
    setStep(2);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (creatingCommunity) return;
    if (!place) {
      setError("Elige el lugar de la comunidad.");
      return;
    }
    setError(null);
    try {
      await onSubmitCommunity({
        name: communityName.trim(),
        description: communityDescription.trim() || null,
        coverMediaId,
        place: toPlaceBody(place),
      });
    } catch (err) {
      setError(err?.message || "No se pudo crear la comunidad");
    }
  };

  return (
    <div className="community-creator-page" aria-label="Crear comunidad">
      <PageHeader title="Crear comunidad" onBack={handleBack} backDisabled={creatingCommunity} backLabel="Volver" />

      {step === 1 ? (
        <form className="community-creator-form" onSubmit={handleContinue}>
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
              placeholder="Cuéntanos de qué va la comunidad…"
              rows="4"
            />
          </SectionCard>

          <FormError message={error} />

          <Button type="submit" disabled={uploadingImage}>Continuar</Button>
        </form>
      ) : (
        <form className="community-creator-form" onSubmit={handleSubmit}>
          <SectionCard>
            <CommunityPlacePicker value={place} onChange={setPlace} disabled={creatingCommunity} />
          </SectionCard>

          {place && nearby === null && (
            <div aria-label="Buscando comunidades cerca">
              <Skeleton width="60%" height="1rem" />
            </div>
          )}
          {nearby?.length > 0 && <NearbyCommunities communities={nearby} />}

          <FormError message={error} />

          <Button type="submit" loading={creatingCommunity}>Crear comunidad</Button>
        </form>
      )}
    </div>
  );
};

export default CommunityCreatorPanel;
