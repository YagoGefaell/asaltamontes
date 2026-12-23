import { useCallback, useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { FaHeart, FaPaperPlane, FaRegHeart } from "react-icons/fa";
import { VerifiedBadge } from "../../../shared/ui/VerifiedBadge";
import Button from "../../../shared/forms/Button";
import Avatar from "../../../shared/ui/Avatar";
import PopoverMenu, { PopoverMenuItem } from "../../../shared/ui/PopoverMenu";
import { useLongPress } from "../../../shared/hooks/useLongPress";
import { reportPath } from "../../reports/utils/reportPath";
import { useAuth } from "../../auth/hooks/useAuth";
import ConfirmSheet from "../../../shared/ui/ConfirmSheet";
import Skeleton from "../../../shared/ui/Skeleton";
import { useCursorList } from "../../communities/hooks/useCursorList";
import {
  COMMENT_BODY_MAX,
  createCommentRequest,
  deleteCommentRequest,
  getCommentsRequest,
  likeCommentRequest,
  unlikeCommentRequest,
} from "../services/posts.service";
import { formatAge } from "../../notifications/utils/notificationText";
import "./PostComments.css";
import LoadMore from "../../../shared/ui/LoadMore";
import i18n from "../../../i18n/index.js";
import { useTranslation } from "react-i18next";

/**
 * Text of one comment. Like a chat message (T29ac), a long press, right click or Enter opens its menu (Yago, 2026-11-19):
 * no «…» button, so the text keeps the width.
 */
function CommentBody({ comment, name, hasMenu, active, onOpenMenu }) {
  const { t } = useTranslation();
  const open = useCallback((point) => onOpenMenu(comment, point), [comment, onOpenMenu]);
  const pressHandlers = useLongPress(open);
  const onKeyDown = (event) => {
    if (event.target !== event.currentTarget || (event.key !== "Enter" && event.key !== " ")) return;
    event.preventDefault();
    const rect = event.currentTarget.getBoundingClientRect();
    open({ x: rect.left, y: rect.bottom });
  };
  const content = (
    <>
      <p className="post-comment__text">
        <Link to={`/users/${encodeURIComponent(comment.author.username)}`} className="post-comment__name">{name}</Link>
        {comment.author.verified && <VerifiedBadge className="post-comment__verified" label={t("posts.verified")} />}{" "}
        {comment.body}
      </p>
      <span className="post-comment__age">{formatAge(comment.createdAt)}</span>
    </>
  );
  if (!hasMenu) return <div className="post-comment__content">{content}</div>;
  return (
    <div
      className={`post-comment__content post-comment__content--pressable${active ? " post-comment__content--active" : ""}`}
      tabIndex={0}
      aria-haspopup="menu"
      aria-label={t("posts.commentLabel", { name })}
      onKeyDown={onKeyDown}
      {...pressHandlers}
    >
      {content}
    </div>
  );
}

/** The server's order (`createdAt`, then public id): a comment she sends goes after the pages still to load (BUG-222). */
function byCreatedAt(a, b) {
  const diff = Date.parse(a.createdAt) - Date.parse(b.createdAt);
  if (diff) return diff;
  return a.id < b.id ? -1 : a.id > b.id ? 1 : 0;
}

function sendError(error) {
  if (error.status === 429) return i18n.t("posts.tooFast");
  if (error.status === 403) return i18n.t("posts.cannotComment");
  return error.message;
}

/**
 * Comments of a publication (T22b): oldest first, more load by themselves at the end (T39) with the `after` cursor, the field to
 * write at the end. «Eliminar» follows each comment's `canDelete` (hers, moderation or the owner of the profile post, D-027).
 * `onCountChange(delta)` keeps the counter of the card in sync.
 */
export default function PostComments({ postId, onCountChange }) {
  const { t } = useTranslation();
  const fetchPage = useCallback((after) => getCommentsRequest(postId, after), [postId]);
  const { items, setItems, loading, loadingMore, error, hasMore, loadMore, reload, removeItem } = useCursorList(fetchPage);
  // A failed next page keeps what is loaded, and LoadMore to retry only that page (BUG-219). Without more pages it was the
  // first one: a comment she has just sent must not pass for the whole list
  const failed = Boolean(error) && (items.length === 0 || !hasMore);
  const comments = useMemo(() => [...items].sort(byCreatedAt), [items]);
  const { currentUser } = useAuth();
  const navigate = useNavigate();
  const [text, setText] = useState("");
  const [sending, setSending] = useState(false);
  const [formError, setFormError] = useState("");
  const [toDelete, setToDelete] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState("");
  const [liking, setLiking] = useState(() => new Set());
  const [likeError, setLikeError] = useState(null); // { id, message }
  const [menu, setMenu] = useState(null); // { comment, point }
  const openMenu = useCallback((comment, point) => setMenu({ comment, point }), []);
  const closeMenu = useCallback(() => setMenu(null), []);
  const isOthers = (comment) => Boolean(currentUser) && comment.author.username !== currentUser.username;

  const patchComment = useCallback(
    (id, changes) => setItems((prev) => prev.map((c) => (c.id === id ? { ...c, ...changes } : c))),
    [setItems],
  );

  // T50b: flips at once and goes back if the server refuses; the server's answer then fixes the exact count
  const toggleLike = async (comment) => {
    if (liking.has(comment.id)) return;
    const before = { likedByMe: Boolean(comment.likedByMe), likeCount: comment.likeCount ?? 0 };
    const liked = !before.likedByMe;
    setLiking((prev) => new Set(prev).add(comment.id));
    setLikeError(null);
    patchComment(comment.id, { likedByMe: liked, likeCount: Math.max(0, before.likeCount + (liked ? 1 : -1)) });
    try {
      const state = liked ? await likeCommentRequest(postId, comment.id) : await unlikeCommentRequest(postId, comment.id);
      patchComment(comment.id, { likedByMe: state.likedByMe, likeCount: state.likeCount });
    } catch (requestError) {
      patchComment(comment.id, before);
      setLikeError({ id: comment.id, message: requestError.message });
    } finally {
      setLiking((prev) => {
        const next = new Set(prev);
        next.delete(comment.id);
        return next;
      });
    }
  };

  const send = async (event) => {
    event.preventDefault();
    const body = text.trim();
    if (!body || sending) return;
    setSending(true);
    setFormError("");
    try {
      const created = await createCommentRequest(postId, body);
      setItems((prev) => (prev.some((c) => c.id === created.id) ? prev : [...prev, created]));
      setText("");
      onCountChange?.(1);
    } catch (requestError) {
      setFormError(sendError(requestError));
    } finally {
      setSending(false);
    }
  };

  const confirmDelete = async () => {
    setDeleting(true);
    setDeleteError("");
    try {
      await deleteCommentRequest(postId, toDelete.id);
      removeItem((comment) => comment.id === toDelete.id);
      onCountChange?.(-1);
      setToDelete(null);
    } catch (requestError) {
      setDeleteError(requestError.message);
    } finally {
      setDeleting(false);
    }
  };

  return (
    <section className="post-comments" aria-label={t("posts.commentsTitle")}>
      <div className="post-comments__scroll">
      {loading && (
        <div className="post-comments__skeletons" data-testid="comments-skeleton">
          <Skeleton height="48px" />
          <Skeleton height="48px" />
        </div>
      )}
      {!loading && failed && (
        <div className="post-comments__error" role="alert">
          <p>{error.message || t("posts.commentsError")}</p>
          <Button variant="outline" size="small" onClick={reload}>{t("offline.retry")}</Button>
        </div>
      )}
      {!loading && !failed && items.length === 0 && <p className="post-comments__empty">{t("posts.firstComment")}</p>}
      {!loading && !failed && (
        <ul className="post-comments__list">
          {comments.map((comment) => {
            const name = comment.author.fullName || comment.author.username;
            return (
              <li key={comment.id} className="post-comment">
                <Link to={`/users/${encodeURIComponent(comment.author.username)}`} aria-label={t("posts.profileLabel", { name })}>
                  <Avatar src={comment.author.profilePictureUrl} name={name} size="sm" />
                </Link>
                <div className="post-comment__main">
                  <CommentBody
                    comment={comment}
                    name={name}
                    hasMenu={comment.canDelete || isOthers(comment)}
                    active={menu?.comment.id === comment.id}
                    onOpenMenu={openMenu}
                  />
                  {likeError?.id === comment.id && <p className="post-comment__error" role="alert">{likeError.message}</p>}
                </div>
                <button
                  type="button"
                  className={`post-comment__like${comment.likedByMe ? " post-comment__like--on" : ""}`}
                  aria-pressed={Boolean(comment.likedByMe)}
                  aria-label={comment.likedByMe ? t("posts.unlikeComment", { name }) : t("posts.likeComment", { name })}
                  onClick={() => toggleLike(comment)}
                >
                  {comment.likedByMe ? <FaHeart aria-hidden="true" /> : <FaRegHeart aria-hidden="true" />}
                  {comment.likeCount > 0 && <span className="post-comment__like-count">{comment.likeCount}</span>}
                </button>
              </li>
            );
          })}
        </ul>
      )}
      {!loading && !failed && (
        <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} label={t("posts.moreComments")} className="post-comments__more" />
      )}
      </div>

      <form className="post-comments__form" onSubmit={send}>
        <input
          type="text"
          className="post-comments__input"
          aria-label={t("posts.write")}
          placeholder={t("posts.write")}
          maxLength={COMMENT_BODY_MAX}
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
        <button type="submit" className="post-comments__send" disabled={sending || !text.trim()} aria-label={t("posts.send")}>
          <FaPaperPlane aria-hidden="true" />
        </button>
      </form>
      {formError && <p className="post-comments__form-error" role="alert">{formError}</p>}

      <PopoverMenu open={Boolean(menu)} onClose={closeMenu} position={menu?.point} label={t("posts.commentOptions")}>
        {menu && isOthers(menu.comment) && (
          <PopoverMenuItem onClick={() => navigate(reportPath("COMMENT", menu.comment.id))}>{t("posts.reportComment")}</PopoverMenuItem>
        )}
        {menu?.comment.canDelete && (
          <PopoverMenuItem danger onClick={() => { setDeleteError(""); setToDelete(menu.comment); }}>{t("posts.deleteComment")}</PopoverMenuItem>
        )}
      </PopoverMenu>

      <ConfirmSheet
        open={Boolean(toDelete)}
        title={t("posts.deleteComment")}
        message={t("posts.deleteCommentText")}
        confirmLabel={t("posts.deleteConfirm")}
        destructive
        loading={deleting}
        error={deleteError}
        onConfirm={confirmDelete}
        onCancel={() => setToDelete(null)}
      />
    </section>
  );
}
