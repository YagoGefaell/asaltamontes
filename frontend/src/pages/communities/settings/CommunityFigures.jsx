import { useCallback, useEffect, useRef, useState } from "react";
import Button from "../../../shared/forms/Button";
import FormError from "../../../shared/forms/FormError";
import EmptyNote from "../../../shared/ui/EmptyNote";
import Skeleton from "../../../shared/ui/Skeleton";
import { getCommunityFiguresRequest } from "../../../features/communities/services/figures.service";
import { weekLabel } from "../../../features/communities/utils/weekLabel";
import "./CommunityFigures.css";

const LOAD_ERROR = "No se han podido cargar las cifras.";
const COLUMNS = [
  { key: "uniqueAttendees", label: "Asistentes" },
  { key: "celebratedEvents", label: "Quedadas" },
  { key: "activeOrganizers", label: "Organizadoras" },
];

/**
 * T69c-2: weekly figures of a verified community for its captains (owner and moderators). Only counts, no names; the
 * newest week first.
 */
export default function CommunityFigures({ community }) {
  const { figures, loading, error, reload } = useCommunityFigures(community.slug);

  if (loading) return <FiguresSkeleton />;
  if (error) {
    return (
      <>
        <FormError message={error} />
        <Button variant="ghost" onClick={reload}>Reintentar</Button>
      </>
    );
  }
  if (!figures) return null;

  const last = figures.weeks.length - 1;
  const rows = figures.weeks.map((monday, index) => ({ monday, index })).reverse();
  const empty = COLUMNS.every(({ key }) => figures[key].every((value) => value === 0));

  return (
    <>
      <div className="community-figures__wrap">
        <table className="community-figures__table" aria-label="Cifras por semana">
          <thead>
            <tr>
              <th scope="col">Semana</th>
              {COLUMNS.map((column) => <th key={column.key} scope="col">{column.label}</th>)}
            </tr>
          </thead>
          <tbody>
            {rows.map(({ monday, index }) => (
              <tr key={monday}>
                <th scope="row">{weekLabel(monday, index === last)}</th>
                {COLUMNS.map((column) => <td key={column.key}>{figures[column.key][index]}</td>)}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {empty && <EmptyNote text="Aún no hay quedadas celebradas en la comunidad." />}
    </>
  );
}

function FiguresSkeleton() {
  return (
    <div className="community-figures__wrap community-figures__skeleton" aria-busy="true">
      {[0, 1, 2, 3, 4, 5].map((row) => <Skeleton key={row} width="100%" height="1.25rem" />)}
    </div>
  );
}

function useCommunityFigures(slug) {
  const [figures, setFigures] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const generation = useRef(0);

  const load = useCallback(async () => {
    const mine = ++generation.current;
    setLoading(true);
    setError("");
    try {
      const result = await getCommunityFiguresRequest(slug);
      if (mine === generation.current) setFigures(result);
    } catch (err) {
      if (mine === generation.current) setError(err?.status === 403 ? err.message || LOAD_ERROR : LOAD_ERROR);
    } finally {
      if (mine === generation.current) setLoading(false);
    }
  }, [slug]);

  useEffect(() => {
    load();
  }, [load]);

  return { figures, loading, error, reload: load };
}
