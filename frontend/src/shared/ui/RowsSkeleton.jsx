import { useTranslation } from "react-i18next";
import Skeleton from "./Skeleton";
import "./RowsSkeleton.css";

// Different widths so the rows read as names, not as bars
const NAME_WIDTHS = ["45%", "60%", "38%", "52%", "41%", "56%"];
const DETAIL_WIDTHS = ["30%", "25%", "35%", "28%", "32%", "22%"];

/**
 * Carga de una lista de filas (T70c): la forma real de la fila en lugar de «Cargando…».
 * `avatar`: tamaño en px del círculo de la izquierda (`0` sin avatar); `lines`: 1 o 2 líneas de texto;
 * `action`: `"end"` (botón a la derecha, como Seguir), `"toggle"` (interruptor a la derecha, como un ajuste),
 * `"below"` (dos botones debajo, como una solicitud) o nada. `flush` quita el margen lateral, para listas que ya lo tienen.
 */
export default function RowsSkeleton({ count = 4, avatar = 44, lines = 2, action = null, label, flush = false, className = "" }) {
  const { t } = useTranslation();
  const classes = ["rows-skeleton", flush ? "rows-skeleton--flush" : "", className].filter(Boolean).join(" ");
  return (
    <div className={classes} role="status" aria-label={label ?? t("common.loadingShort")}>
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className="rows-skeleton__row">
          <div className="rows-skeleton__main">
            {avatar > 0 && <Skeleton width={`${avatar}px`} height={`${avatar}px`} circle className="rows-skeleton__avatar" />}
            <div className="rows-skeleton__lines">
              <Skeleton width={NAME_WIDTHS[i % NAME_WIDTHS.length]} height="0.875rem" />
              {lines > 1 && <Skeleton width={DETAIL_WIDTHS[i % DETAIL_WIDTHS.length]} height="0.75rem" />}
            </div>
            {action === "end" && <Skeleton width="88px" height="32px" className="rows-skeleton__pill" />}
            {action === "toggle" && <Skeleton width="50px" height="26px" className="rows-skeleton__pill" />}
          </div>
          {action === "below" && (
            <div className="rows-skeleton__buttons">
              <Skeleton width="88px" height="32px" className="rows-skeleton__pill" />
              <Skeleton width="88px" height="32px" className="rows-skeleton__pill" />
            </div>
          )}
        </div>
      ))}
    </div>
  );
}
