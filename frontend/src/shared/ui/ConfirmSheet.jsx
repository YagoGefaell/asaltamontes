import { useTranslation } from "react-i18next";
import BottomSheet from "./BottomSheet";
import Button from "../forms/Button";
import FormError from "../forms/FormError";
import "./ConfirmSheet.css";

/**
 * Confirmación de lo irreversible en una hoja inferior (DESIGN.md «Diálogos y avisos»).
 * `error` muestra el fallo dentro de la propia hoja, que sigue abierta para reintentar.
 */
export default function ConfirmSheet({
  open,
  title,
  message,
  confirmLabel,
  cancelLabel,
  destructive = false,
  loading = false,
  error = "",
  children,
  onConfirm,
  onCancel,
}) {
  const { t } = useTranslation();
  return (
    <BottomSheet
      open={open}
      title={title}
      onClose={onCancel}
      footer={(
        <>
          <FormError message={error} />
          <Button variant={destructive ? "danger" : "primary"} loading={loading} onClick={onConfirm}>{confirmLabel ?? t("common.confirm")}</Button>
          <Button variant="ghost" onClick={onCancel}>{cancelLabel ?? t("common.cancel")}</Button>
        </>
      )}
    >
      <p className="confirm-sheet__message">{message}</p>
      {children}
    </BottomSheet>
  );
}
