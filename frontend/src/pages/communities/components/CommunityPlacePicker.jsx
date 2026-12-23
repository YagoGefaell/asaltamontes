import { useState } from "react";
import { FaLocationArrow } from "react-icons/fa";
import PlaceAutocomplete from "../../../features/events/components/PlaceAutocomplete.jsx";
import { useHomeArea } from "../../../features/events/hooks/useHomeArea.js";
import { canLocate } from "../../../features/events/hooks/useLocateZone.js";
import { zoneAt } from "../../../features/events/services/places.service.js";
import FormError from "../../../shared/forms/FormError.jsx";
import { Chip } from "../../../shared/ui/Chip.jsx";
import "./CommunityPlace.css";
import { useTranslation } from "react-i18next";

const PLACE_MAX = 80;

function currentPosition() {
  return new Promise((resolve, reject) => {
    // Only the town is wanted: a coarse, recent position is enough and answers sooner
    navigator.geolocation.getCurrentPosition(({ coords }) => resolve(coords), reject,
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 600000 });
  });
}

/** The place as the picker holds it, from a Photon suggestion. Null without a country: the API needs it. */
const fromSuggestion = (place) => place.country
  ? { name: place.name, province: place.province, country: place.country, latitude: place.latitude, longitude: place.longitude }
  : null;

/**
 * The place of a community (D-081): a town, searched with the suggestions near her zone first, or «Usar mi ubicación»,
 * which keeps only the town and its centre (never her position). `value` is the picked place or null; typing over it
 * drops it until another one is picked.
 */
export default function CommunityPlacePicker({ id = "community-place", value, onChange, disabled = false, error }) {
  const { t } = useTranslation();
  const homeArea = useHomeArea();
  const [text, setText] = useState(value?.name || "");
  const [locating, setLocating] = useState(false);
  const [localError, setLocalError] = useState("");

  const pick = (place) => {
    setLocalError("");
    if (!place) {
      setLocalError(t("communityForm.pickTown"));
      onChange(null);
      return;
    }
    setText(place.name);
    onChange(place);
  };

  const locate = async () => {
    setLocating(true);
    setLocalError("");
    try {
      const coords = await currentPosition();
      const town = await zoneAt({ latitude: coords.latitude, longitude: coords.longitude });
      if (!town?.country) throw new Error("no town");
      pick({ name: town.city, province: town.province, country: town.country, latitude: town.latitude, longitude: town.longitude });
    } catch {
      setLocalError(t("communityForm.locateError"));
    } finally {
      setLocating(false);
    }
  };

  const region = value ? [value.province, value.country].filter(Boolean).join(" · ") : "";

  return (
    <div className="community-place">
      <PlaceAutocomplete
        id={id}
        label={t("communityForm.place")}
        ariaLabel={t("communityForm.place")}
        placeholder={t("communityForm.placePlaceholder")}
        emptyText={t("communityForm.placeEmpty")}
        errorText={t("communityForm.placeError")}
        layer="city"
        near={homeArea || null}
        value={text}
        maxLength={PLACE_MAX}
        disabled={disabled}
        error={error}
        onChange={(typed) => {
          setText(typed);
          if (value) onChange(null);
        }}
        onPick={(place) => pick(fromSuggestion(place))}
      />
      {region && <p className="community-place__region">{region}</p>}
      {canLocate() && (
        <Chip className="community-place__locate" onClick={locate} disabled={disabled || locating}>
          <FaLocationArrow aria-hidden="true" /> {locating ? t("eventForm.locating") : t("eventForm.useLocation")}
        </Chip>
      )}
      <FormError message={localError} />
    </div>
  );
}
