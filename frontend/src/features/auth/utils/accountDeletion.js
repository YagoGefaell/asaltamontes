/** The 409 of a deletion: the backend only refuses it to the last administrator of the platform (BUG-201). */
import i18n from "../../../i18n/index.js";

export const lastAdminMessage = () => i18n.t("settings.deleteAccount.lastAdmin");
