import { useNavigate } from "react-router-dom";
import { OverflowMenu, PopoverMenuItem } from "../../../shared/ui/PopoverMenu";
import { reportPath } from "../utils/reportPath";
import { useTranslation } from "react-i18next";

/**
 * «⋯» button of a detail screen whose menu has «Denunciar» (T23b2). The report opens on its own screen
 * (`/report`), never on top of the menu. `className` styles the trigger like the neighbouring buttons.
 */
export default function ReportMenu({ menuTitle, actionLabel, targetType, target, className }) {
  const { t } = useTranslation();
  const navigate = useNavigate();

  return (
    <OverflowMenu menuLabel={menuTitle} buttonClassName={className}>
      <PopoverMenuItem danger onClick={() => navigate(reportPath(targetType, target))}>
        {actionLabel ?? t("report.action")}
      </PopoverMenuItem>
    </OverflowMenu>
  );
}
