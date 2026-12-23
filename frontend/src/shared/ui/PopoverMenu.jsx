import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { FiMoreHorizontal } from "react-icons/fi";
import { useTranslation } from "react-i18next";
import { computeMenuPosition } from "./popoverPosition";
import "./PopoverMenu.css";

const ITEM = '[role="menuitem"]:not(:disabled)';

/** Rectángulo del ancla: un rectángulo (`anchorRect`), un punto (`position`) o un elemento (`anchorRef`). */
function resolveAnchor(anchorRef, anchorRect, position) {
  if (anchorRect) {
    const left = anchorRect.x ?? anchorRect.left ?? 0;
    const top = anchorRect.y ?? anchorRect.top ?? 0;
    return { left, top, right: left + (anchorRect.width ?? 0), bottom: top + (anchorRect.height ?? 0) };
  }
  if (position) return { left: position.x, top: position.y, right: position.x, bottom: position.y };
  const element = anchorRef?.current;
  if (element) {
    const rect = element.getBoundingClientRect();
    return { left: rect.left, top: rect.top, right: rect.right, bottom: rect.bottom };
  }
  return null;
}

/**
 * Menú flotante (bocadillo) accesible, controlado. Se ancla a un botón (`anchorRef`) o a unas coordenadas
 * arbitrarias (`anchorRect` = {x, y, width, height} / DOMRect, o `position` = {x, y}), p. ej. el menú de un mensaje.
 * Los elementos son `PopoverMenuItem`. Flechas, Inicio/Fin, Escape (devuelve el foco), clic fuera y, por
 * defecto, cierra al elegir (`closeOnSelect={false}` para mantenerlo abierto, p. ej. si una acción puede fallar).
 */
export default function PopoverMenu({ open, onClose, label, anchorRef, anchorRect, position, closeOnSelect = true, className = "", children }) {
  const menuRef = useRef(null);
  const onCloseRef = useRef(onClose);
  const [coords, setCoords] = useState(null);

  useEffect(() => {
    onCloseRef.current = onClose;
  }, [onClose]);

  const place = useCallback(() => {
    const menu = menuRef.current;
    const anchor = resolveAnchor(anchorRef, anchorRect, position);
    if (!menu || !anchor) return;
    setCoords(
      computeMenuPosition(anchor, { width: menu.offsetWidth, height: menu.offsetHeight }, { width: window.innerWidth, height: window.innerHeight }),
    );
  }, [anchorRef, anchorRect, position]);

  useLayoutEffect(() => {
    if (open) place();
  }, [open, place, children]);

  useEffect(() => {
    if (!open) return undefined;
    const previouslyFocused = anchorRef?.current || document.activeElement;
    menuRef.current?.querySelector(ITEM)?.focus();

    const close = () => onCloseRef.current?.();
    const onPointerDown = (event) => {
      if (menuRef.current?.contains(event.target)) return;
      if (anchorRef?.current?.contains(event.target)) return; // el propio botón alterna
      close();
    };
    const onKeyDown = (event) => {
      if (event.key === "Escape") {
        event.stopPropagation();
        close();
        return;
      }
      if (event.key === "Tab") {
        close();
        return;
      }
      const items = Array.from(menuRef.current?.querySelectorAll(ITEM) || []);
      if (items.length === 0) return;
      const index = items.indexOf(document.activeElement);
      let next = null;
      if (event.key === "ArrowDown") next = items[(index + 1) % items.length];
      else if (event.key === "ArrowUp") next = items[(index - 1 + items.length) % items.length];
      else if (event.key === "Home") next = items[0];
      else if (event.key === "End") next = items[items.length - 1];
      if (next) {
        event.preventDefault();
        next.focus();
      }
    };
    const onScrollOrResize = (event) => {
      if (event.target instanceof Node && menuRef.current?.contains(event.target)) return;
      close();
    };

    document.addEventListener("pointerdown", onPointerDown, true);
    document.addEventListener("keydown", onKeyDown, true);
    window.addEventListener("resize", onScrollOrResize);
    window.addEventListener("scroll", onScrollOrResize, true);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown, true);
      document.removeEventListener("keydown", onKeyDown, true);
      window.removeEventListener("resize", onScrollOrResize);
      window.removeEventListener("scroll", onScrollOrResize, true);
      if (previouslyFocused instanceof HTMLElement && previouslyFocused.isConnected) previouslyFocused.focus();
    };
  }, [open, anchorRef]);

  if (!open) return null;

  const onClick = (event) => {
    if (closeOnSelect && event.target instanceof Element && event.target.closest(ITEM)) onClose?.();
  };

  return createPortal(
    <div
      ref={menuRef}
      role="menu"
      aria-label={label}
      className={["popover-menu", className].filter(Boolean).join(" ")}
      style={coords ? { left: coords.left, top: coords.top } : { left: 0, top: 0, visibility: "hidden" }}
      onClick={onClick}
      onContextMenu={(event) => event.preventDefault()}
    >
      {children}
    </div>,
    document.body,
  );
}

/** Opción del menú. `danger` = acción destructiva (en rojo y al final). */
export function PopoverMenuItem({ danger = false, className = "", children, ...props }) {
  return (
    <button
      type="button"
      role="menuitem"
      className={["popover-menu__item", danger ? "popover-menu__item--danger" : "", className].filter(Boolean).join(" ")}
      {...props}
    >
      {children}
    </button>
  );
}

/**
 * Botón «⋯» con su menú: el caso habitual. `children` son `PopoverMenuItem`. Con `closeOnSelect={false}`
 * hay que pasar `open`/`onOpenChange` (controlado) para cerrarlo a mano.
 */
export function OverflowMenu({ label, menuLabel, buttonClassName, closeOnSelect = true, open: controlledOpen, onOpenChange, children }) {
  const { t } = useTranslation();
  const buttonText = label ?? t("common.moreOptions");
  const buttonRef = useRef(null);
  const [innerOpen, setInnerOpen] = useState(false);
  const open = controlledOpen ?? innerOpen;
  const setOpen = (value) => {
    if (controlledOpen === undefined) setInnerOpen(value);
    onOpenChange?.(value);
  };

  return (
    <>
      <button
        ref={buttonRef}
        type="button"
        className={buttonClassName}
        onClick={() => setOpen(!open)}
        aria-label={buttonText}
        aria-haspopup="menu"
        aria-expanded={open}
      >
        <FiMoreHorizontal aria-hidden="true" />
      </button>
      <PopoverMenu open={open} onClose={() => setOpen(false)} anchorRef={buttonRef} label={menuLabel || buttonText} closeOnSelect={closeOnSelect}>
        {children}
      </PopoverMenu>
    </>
  );
}
