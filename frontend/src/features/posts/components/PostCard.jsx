import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { FaHeart, FaRegComment, FaRegHeart } from "react-icons/fa";
import Avatar from "../../../shared/ui/Avatar";
import BottomSheet from "../../../shared/ui/BottomSheet";
import { OverflowMenu, PopoverMenuItem } from "../../../shared/ui/PopoverMenu";
import { VerifiedBadge } from "../../../shared/ui/VerifiedBadge";
import ConfirmSheet from "../../../shared/ui/ConfirmSheet";
import { reportPath } from "../../reports/utils/reportPath";
import { useAuth } from "../../auth/hooks/useAuth";
import PostComments from "./PostComments";
import { communityPath } from "../../communities/utils/communityPath";
import { deletePostRequest, likePostRequest, unlikePostRequest } from "../services/posts.service";
import { formatAge } from "../../notifications/utils/notificationText";
import { setPostDuplicatesEventRequest } from "../../admin/services/admin.service";
import "./PostCard.css";
import { useTranslation } from "react-i18next";

/**
 * Publication (T22b): author and community, text, photos, like and comments. «Eliminar» only when
 * the API says `canDelete`. V-6 (T69c): the API sends `duplicatesEvent` (true/false) only to an ADMIN, who gets
 * «Duplica una quedada» in the ⋯ to mark it (or take the mark away). A community post is signed by the community (T38, D-032): its picture, name and seal;
 * the API sends `author` only to the staff of that community (and to herself), shown as «Publicado por @usuaria». In the feed and the profiles a photo is cropped between 1.91:1 and 4:5 and opens `/posts/:id` (T29ah); with `detail` it shows whole. The comment button opens the comments in a bottom sheet (`openComments`: already open).
 * `onChange(update)` (optional) gets `(post) => post` with each change of like, comments or mark, so a list with a
 * cache can keep it (BUG-221); the card itself keeps its own state either way.
 */
// In the feed the photo leads to the whole post, where it shows uncropped (T29ah)
function PhotoLink({ to, enabled, children }) {
  const { t } = useTranslation();
  return enabled ? <Link to={to} className="post-card__media-link" aria-label={t("posts.open")}>{children}</Link> : children;
}

export default function PostCard({ post, openComments = false, detail = false, onDeleted, onChange }) {
  const { t } = useTranslation();
  const [commentCount, setCommentCount] = useState(post.commentCount);
  const [commentsOpen, setCommentsOpen] = useState(openComments);
  const [likedByMe, setLikedByMe] = useState(post.likedByMe);
  const [likeCount, setLikeCount] = useState(post.likeCount);
  const [likeError, setLikeError] = useState("");
  const [liking, setLiking] = useState(false);
  const { currentUser } = useAuth();
  const navigate = useNavigate();
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState("");
  const [duplicatesEvent, setDuplicatesEvent] = useState(post.duplicatesEvent);
  const [markError, setMarkError] = useState("");
  const canMark = typeof post.duplicatesEvent === "boolean";

  const { author, community, media = [] } = post;
  const authorName = author ? author.fullName || author.username : "";
  const signer = community
    ? { name: community.name, picture: community.imageUrl, path: communityPath(community), label: t("posts.communityLabel", { name: community.name }) }
    : { name: authorName, picture: author?.profilePictureUrl, path: `/users/${encodeURIComponent(author?.username ?? "")}`, label: t("posts.profileLabel", { name: authorName }) };
  // Without author (a community post for who is not its staff) it is never hers
  const canReport = Boolean(currentUser) && author?.username !== currentUser.username;

  // The server answers with the state after the call, so a double tap cannot drift the counter
  const toggleLike = async () => {
    if (liking) return;
    setLiking(true);
    setLikeError("");
    try {
      const state = likedByMe ? await unlikePostRequest(post.id) : await likePostRequest(post.id);
      setLikedByMe(state.likedByMe);
      setLikeCount(state.likeCount);
      onChange?.((cached) => ({ ...cached, likedByMe: state.likedByMe, likeCount: state.likeCount }));
    } catch (error) {
      setLikeError(error.message);
    } finally {
      setLiking(false);
    }
  };

  // Reversible: no confirmation, the label of the ⋯ shows the new state
  const toggleDuplicatesEvent = async () => {
    setMarkError("");
    try {
      await setPostDuplicatesEventRequest(post.id, !duplicatesEvent);
      setDuplicatesEvent(!duplicatesEvent);
      onChange?.((cached) => ({ ...cached, duplicatesEvent: !duplicatesEvent }));
    } catch (error) {
      setMarkError(error.message);
    }
  };

  const confirmDelete = async () => {
    setDeleting(true);
    setDeleteError("");
    try {
      await deletePostRequest(post.id);
      setConfirmOpen(false);
      onDeleted?.(post);
    } catch (error) {
      setDeleteError(error.message);
    } finally {
      setDeleting(false);
    }
  };

  const commentLabel = t("posts.comments", { count: commentCount });

  return (
    <article className="post-card" aria-label={t("posts.postBy", { name: signer.name })}>
      <header className="post-card__header">
        <Link to={signer.path} className="post-card__author" aria-label={signer.label}>
          <Avatar src={signer.picture} name={signer.name} size="sm" />
        </Link>
        <div className="post-card__who">
          <span className="post-card__title">
            <Link to={signer.path} className="post-card__name">{signer.name}</Link>
            {community?.verified && <VerifiedBadge className="post-card__verified" />}
            {!community && author?.verified && <VerifiedBadge className="post-card__verified" label={t("posts.verified")} />}
          </span>
          <span className="post-card__meta">
            {formatAge(post.createdAt)}
            {community && author && (
              // Only the staff of the community (and herself) get the author (D-032)
              <>
                {` · ${t("posts.postedBy")} `}
                <Link to={`/users/${encodeURIComponent(author.username)}`} className="post-card__byline-link">@{author.username}</Link>
              </>
            )}
          </span>
        </div>
        {(post.canDelete || canReport || canMark) && (
          <OverflowMenu buttonClassName="post-card__more" menuLabel={t("posts.menu")}>
            {canMark && (
              <PopoverMenuItem onClick={toggleDuplicatesEvent}>
                {duplicatesEvent ? t("posts.unmarkDuplicate") : t("posts.markDuplicate")}
              </PopoverMenuItem>
            )}
            {canReport && (
              <PopoverMenuItem onClick={() => navigate(reportPath("POST", post.id))}>{t("posts.report")}</PopoverMenuItem>
            )}
            {post.canDelete && (
              <PopoverMenuItem danger onClick={() => { setDeleteError(""); setConfirmOpen(true); }}>{t("posts.delete")}</PopoverMenuItem>
            )}
          </OverflowMenu>
        )}
      </header>

      <p className="post-card__body">{post.body}</p>

      {media.length > 0 && (
        <PhotoLink to={`/posts/${post.id}`} enabled={!detail}>
          <div className={`post-card__media post-card__media--${media.length}${detail ? " post-card__media--detail" : ""}`}>
            {media.map((photo, index) => (
              // The browser picks 640 or 1280 px by the width it shows and the density of the screen (T36x): a single photo
              // takes the whole card, in a grid each one about half
              <img
                key={photo.large || index}
                src={media.length === 1 ? photo.large : photo.medium}
                srcSet={`${photo.medium} 640w, ${photo.large} 1280w`}
                sizes={media.length === 1 ? "(max-width: 480px) 100vw, 480px" : "(max-width: 480px) 50vw, 240px"}
                alt=""
                loading="lazy"
                decoding="async"
              />
            ))}
          </div>
        </PhotoLink>
      )}

      <footer className="post-card__actions">
        <button
          type="button"
          className={`post-card__action${likedByMe ? " post-card__action--liked" : ""}`}
          onClick={toggleLike}
          aria-pressed={likedByMe}
          aria-label={likedByMe ? t("posts.unlike") : t("posts.like")}
        >
          {likedByMe ? <FaHeart aria-hidden="true" /> : <FaRegHeart aria-hidden="true" />}
          <span>{likeCount}</span>
        </button>
        <button type="button" className="post-card__action" onClick={() => setCommentsOpen(true)} aria-label={commentLabel} aria-haspopup="dialog">
          <FaRegComment aria-hidden="true" />
          <span>{commentCount}</span>
        </button>
        {likeError && <span className="post-card__error" role="alert">{likeError}</span>}
        {markError && <span className="post-card__error" role="alert">{markError}</span>}
      </footer>

      <BottomSheet half open={commentsOpen} title={t("posts.commentsTitle")} onClose={() => setCommentsOpen(false)}>
        <PostComments
          postId={post.id}
          onCountChange={(delta) => {
            setCommentCount((count) => Math.max(0, count + delta));
            onChange?.((cached) => ({ ...cached, commentCount: Math.max(0, cached.commentCount + delta) }));
          }}
        />
      </BottomSheet>
      <ConfirmSheet
        open={confirmOpen}
        title={t("posts.delete")}
        message={t("posts.deleteText")}
        confirmLabel={t("posts.deleteConfirm")}
        destructive
        loading={deleting}
        error={deleteError}
        onConfirm={confirmDelete}
        onCancel={() => setConfirmOpen(false)}
      />
    </article>
  );
}
