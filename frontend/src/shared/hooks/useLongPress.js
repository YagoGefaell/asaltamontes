import { useCallback, useEffect, useRef } from "react";

export const LONG_PRESS_MS = 500;
// A finger that moves more than this is scrolling, not pressing
const MOVE_TOLERANCE_PX = 10;

/**
 * Long press (≈ 500 ms, touch or mouse) and right click / context-menu key call `onLongPress({ x, y })` with the point
 * where the menu should open. Moving the finger cancels it, so the chat still scrolls. Returns the handlers to spread
 * on the element.
 */
export function useLongPress(onLongPress, { delay = LONG_PRESS_MS } = {}) {
  const timerRef = useRef(null);
  const startRef = useRef(null);
  const callbackRef = useRef(onLongPress);

  useEffect(() => {
    callbackRef.current = onLongPress;
  }, [onLongPress]);

  const cancel = useCallback(() => {
    clearTimeout(timerRef.current);
    timerRef.current = null;
    startRef.current = null;
  }, []);

  useEffect(() => cancel, [cancel]);

  const onPointerDown = useCallback((event) => {
    if (event.button !== undefined && event.button !== 0) return;
    cancel();
    const point = { x: event.clientX, y: event.clientY };
    startRef.current = point;
    timerRef.current = setTimeout(() => {
      timerRef.current = null;
      startRef.current = null;
      callbackRef.current?.(point);
    }, delay);
  }, [cancel, delay]);

  const onPointerMove = useCallback((event) => {
    const start = startRef.current;
    if (!start) return;
    if (Math.abs(event.clientX - start.x) > MOVE_TOLERANCE_PX || Math.abs(event.clientY - start.y) > MOVE_TOLERANCE_PX) cancel();
  }, [cancel]);

  const onContextMenu = useCallback((event) => {
    event.preventDefault();
    cancel();
    // The context-menu key (or Shift+F10) fires it without coordinates: open at the element
    if (!event.clientX && !event.clientY && event.currentTarget instanceof Element) {
      const rect = event.currentTarget.getBoundingClientRect();
      callbackRef.current?.({ x: rect.left, y: rect.bottom });
      return;
    }
    callbackRef.current?.({ x: event.clientX, y: event.clientY });
  }, [cancel]);

  return {
    onPointerDown,
    onPointerMove,
    onPointerUp: cancel,
    onPointerCancel: cancel,
    onPointerLeave: cancel,
    onContextMenu,
  };
}
