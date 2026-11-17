import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../../auth/hooks/useAuth.js";
import { OverflowMenu, PopoverMenuItem } from "../../../shared/ui/PopoverMenu.jsx";

/** «⋯» del panel para la cuenta de administración (STAFF): no tiene Ajustes, así que su único menú es cerrar sesión. */
export default function StaffMenu() {
  const { logout } = useAuth();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);

  const handleLogout = async () => {
    try {
      await logout();
    } catch {
      // The session is closed on this device either way (AuthProvider clears it in a finally)
    }
    navigate("/access", { replace: true });
  };

  return (
    <OverflowMenu menuLabel="Menú de administración" open={open} onOpenChange={setOpen}>
      <PopoverMenuItem danger onClick={handleLogout}>Cerrar sesión</PopoverMenuItem>
    </OverflowMenu>
  );
}
