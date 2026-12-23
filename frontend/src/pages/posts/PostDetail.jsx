import { useCallback, useEffect, useState } from "react";
import { useParams, useSearchParams } from "react-router-dom";
import Button from "../../shared/forms/Button";
import PageHeader from "../../shared/ui/PageHeader";
import Skeleton from "../../shared/ui/Skeleton";
import PostCard from "../../features/posts/components/PostCard";
import { getPostRequest } from "../../features/posts/services/posts.service";
import "./PostDetail.css";
import useBack from "../../shared/hooks/useBack";
import { useTranslation } from "react-i18next";

/** One publication (T22b). Reached after publishing and from the POST_COMMENT notification, which opens the comments. */
export default function PostDetail() {
  const { t } = useTranslation();
  const { id } = useParams();
  const goBack = useBack("/home");
  const [searchParams] = useSearchParams();
  const [post, setPost] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setPost(await getPostRequest(id));
    } catch (requestError) {
      setPost(null);
      setError(requestError);
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => { load(); }, [load]);

  const notFound = error?.status === 404 || error?.status === 400;

  return (
    <div className="post-detail">
      <PageHeader title={t("posts.menu")} onBack={goBack} backLabel={t("events.back")} />
      {loading && <div className="post-detail__skeleton"><Skeleton height="260px" /></div>}
      {!loading && error && (
        <div className="post-detail__error" role="alert">
          <p>{notFound ? t("posts.gone") : error.message}</p>
          {!notFound && <Button variant="outline" size="small" onClick={load}>{t("offline.retry")}</Button>}
        </div>
      )}
      {!loading && post && (
        <PostCard post={post} detail openComments={searchParams.get("comments") === "1"} onDeleted={goBack} />
      )}
    </div>
  );
}
