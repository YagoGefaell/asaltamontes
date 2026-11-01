import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { FaEllipsisH } from "react-icons/fa";
import BottomSheet from "../../../shared/ui/BottomSheet";
import { reportPath } from "../utils/reportPath";
import "./ReportForm.css";

/**
 * «⋯» button of a detail screen whose menu has «Denunciar» (T23b2). The report opens on its own screen
 * (`/report`), never on top of the menu. `className` styles the trigger like the neighbouring buttons.
 */
export default function ReportMenu({ menuTitle, actionLabel = "Denunciar", targetType, target, className }) {
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);

  return (
    <>
      <button type="button" className={className} onClick={() => setMenuOpen(true)} aria-label="Más opciones" aria-haspopup="dialog">
        <FaEllipsisH aria-hidden="true" />
      </button>
      <BottomSheet open={menuOpen} title={menuTitle} onClose={() => setMenuOpen(false)}>
        <button type="button" className="report-menu__action" onClick={() => navigate(reportPath(targetType, target))}>
          {actionLabel}
        </button>
      </BottomSheet>
    </>
  );
}
