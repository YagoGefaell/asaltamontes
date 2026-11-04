import { useEffect, useId, useRef, useState } from "react";
import { createPortal } from "react-dom";
import "./BottomSheet.css";

const FOCUSABLE =
  'a[href], button:not([disabled]), textarea:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])';
const CLOSE_THRESHOLD = 100; // px arrastrados hacia abajo para cerrar
const FLICK_DISTANCE = 40; // un gesto rápido cierra con menos recorrido...
const FLICK_SPEED = 0.5; // ...si va a más de 0,5 px/ms
const DRAG_START = 8; // px antes de considerar que es un arrastre y no un toque o un scroll
const TEXT_FIELDS = "input, textarea, select";

/** True si el elemento o algún ancestro hasta la hoja está desplazado: ahí el gesto es scroll, no cierre. */
function isScrolled(target, sheet) {
  for (let node = target; node && node !== sheet.parentNode; node = node.parentNode) {
    if (node.scrollTop > 0) return true;
    if (node === sheet) break;
  }
  return false;
}

/**
 * Hoja inferior accesible: `aria-modal`, `Esc` cierra, foco atrapado y devuelto
 * a quien la abrió. Con `half` ocupa siempre la mitad de la pantalla (el cuerpo se desplaza por dentro). Con `draggable` se cierra deslizando hacia abajo desde el asa, la cabecera o el
 * contenido cuando está arriba del todo; si no llega al umbral, vuelve elásticamente.
 *
 * Foco inicial (`initialFocus`): por defecto va a la propia hoja, así no se abre el teclado.
 * `"field"` lo manda al primer control, para formularios que lo piden expresamente.
 */
export default function BottomSheet({ open, title, onClose, children, footer, draggable = true, half = false, initialFocus = "sheet" }) {
  const sheetRef = useRef(null);
  const onCloseRef = useRef(onClose);
  const startY = useRef(null);
  const [dragY, setDragY] = useState(0);
  const titleId = useId();

  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    if (!open) return undefined;
    const previouslyFocused = document.activeElement;
    const sheet = sheetRef.current;
    const first = initialFocus === "field" ? sheet.querySelector(FOCUSABLE) : null;
    (first || sheet).focus({ preventScroll: true });

    const onKeyDown = (event) => {
      if (event.key === "Escape") {
        event.stopPropagation();
        onCloseRef.current?.();
        return;
      }
      if (event.key !== "Tab") return;
      const items = Array.from(sheet.querySelectorAll(FOCUSABLE));
      if (items.length === 0) {
        event.preventDefault();
        return;
      }
      const first = items[0];
      const last = items[items.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    };

    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("keydown", onKeyDown);
      if (previouslyFocused instanceof HTMLElement) previouslyFocused.focus();
    };
    // initialFocus solo cuenta al abrir
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);

  // Deslizar con el dedo: listeners nativos no pasivos para poder impedir el scroll mientras se arrastra.
  useEffect(() => {
    if (!open || !draggable) return undefined;
    const sheet = sheetRef.current;
    let gesture = null; // { y0, t0, dragging, eligible }
    let current = 0;

    const onStart = (event) => {
      const touch = event.touches[0];
      if (event.touches.length !== 1 || !touch) return;
      const target = event.target;
      const eligible = !(target instanceof Element && target.closest(TEXT_FIELDS)) && !isScrolled(target, sheet);
      gesture = { y0: touch.clientY, t0: event.timeStamp, dragging: false, eligible };
    };
    const onMove = (event) => {
      if (!gesture || !gesture.eligible) return;
      const dy = event.touches[0].clientY - gesture.y0;
      if (!gesture.dragging) {
        if (dy > DRAG_START && !isScrolled(event.target, sheet)) {
          gesture.dragging = true;
          gesture.y0 += DRAG_START; // sin salto al empezar
        } else {
          if (dy < -DRAG_START) gesture = null; // va hacia arriba: es scroll
          return;
        }
      }
      const delta = event.touches[0].clientY - gesture.y0;
      if (delta <= 0) {
        current = 0;
        setDragY(0);
        gesture = null;
        return;
      }
      if (event.cancelable) event.preventDefault();
      current = delta;
      setDragY(delta);
    };
    const onEnd = (event) => {
      if (!gesture) return;
      const { dragging, t0 } = gesture;
      gesture = null;
      if (!dragging) return;
      const elapsed = Math.max(1, event.timeStamp - t0);
      const close = current > CLOSE_THRESHOLD || (current > FLICK_DISTANCE && current / elapsed > FLICK_SPEED);
      current = 0;
      setDragY(0); // si no cierra, la transición CSS la devuelve elásticamente
      if (close) onCloseRef.current?.();
    };

    sheet.addEventListener("touchstart", onStart, { passive: true });
    sheet.addEventListener("touchmove", onMove, { passive: false });
    sheet.addEventListener("touchend", onEnd);
    sheet.addEventListener("touchcancel", onEnd);
    return () => {
      sheet.removeEventListener("touchstart", onStart);
      sheet.removeEventListener("touchmove", onMove);
      sheet.removeEventListener("touchend", onEnd);
      sheet.removeEventListener("touchcancel", onEnd);
    };
  }, [open, draggable]);

  if (!open) return null;

  // Ratón y lápiz sobre el asa (el dedo lo gestiona el efecto de touch de arriba)
  const onPointerDown = (event) => {
    if (event.pointerType === "touch") return;
    startY.current = event.clientY;
    event.currentTarget.setPointerCapture?.(event.pointerId);
  };
  const onPointerMove = (event) => {
    if (startY.current === null || event.pointerType === "touch") return;
    setDragY(Math.max(0, event.clientY - startY.current));
  };
  const onPointerEnd = (event) => {
    if (startY.current === null || event.pointerType === "touch") return;
    const shouldClose = dragY > CLOSE_THRESHOLD;
    startY.current = null;
    setDragY(0);
    if (shouldClose) onClose?.();
  };

  return createPortal(
    <div className="bottom-sheet-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose?.()}>
      <div
        ref={sheetRef}
        className={half ? "bottom-sheet bottom-sheet--half" : "bottom-sheet"}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        style={dragY ? { transform: `translateY(${dragY}px)`, transition: "none" } : undefined}
      >
        {draggable && (
          <div
            className="bottom-sheet__handle"
            data-testid="bottom-sheet-handle"
            onPointerDown={onPointerDown}
            onPointerMove={onPointerMove}
            onPointerUp={onPointerEnd}
            onPointerCancel={onPointerEnd}
          >
            <span className="bottom-sheet__grip" />
          </div>
        )}
        <h2 id={titleId} className="bottom-sheet__title">{title}</h2>
        <div className="bottom-sheet__body">{children}</div>
        {footer && <div className="bottom-sheet__footer">{footer}</div>}
      </div>
    </div>,
    document.body,
  );
}
