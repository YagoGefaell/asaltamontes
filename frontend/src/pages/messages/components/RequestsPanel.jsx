import { useTranslation } from "react-i18next";
import PageHeader from "../../../shared/ui/PageHeader";
import EmptyNote from "../../../shared/ui/EmptyNote";
import LoadMore from "../../../shared/ui/LoadMore";
import { formatters } from "../../../utils/helpers";
import { ChatRow } from "./ConversationsPanel";

/** T130 (D-083): her message requests, with the same rows as the chat list. */
const RequestsPane = ({
  requests,
  onEnterChat,
  onBack,
  onAvatarError,
  formatMessageTime,
  hasMore = false,
  loadingMore = false,
  onLoadMore,
}) => {
  const { t } = useTranslation();
  return (
  <>
    <PageHeader title={t("messages.requests")} onBack={onBack} />
    <div className="contacts-list">
      {requests.length === 0 && <EmptyNote text={t("messages.noRequests")} />}
      {requests.map((chat) => (
        <ChatRow
          key={chat.id}
          chat={chat}
          avatarUrl={formatters.avatar(chat.avatarUrl, chat.name, chat.name)}
          initial={formatters.getInitial(chat.name, chat.name)}
          onEnterChat={onEnterChat}
          onAvatarError={onAvatarError}
          formatMessageTime={formatMessageTime}
        />
      ))}
      <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={onLoadMore} label={t("messages.loadMoreRequests")} className="contacts-load-more" />
    </div>
  </>
  );
};

export default RequestsPane;
