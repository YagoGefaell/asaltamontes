package io.github.yagogefaell.asaltamontes.event.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.event.domain.Tag;
import io.github.yagogefaell.asaltamontes.event.dto.AdminTagDto;
import io.github.yagogefaell.asaltamontes.event.dto.TagDto;

/** The closed list of event tags (T84). Short and curated: the listings are bounded, not paged. */
public interface TagRepository extends JpaRepository<Tag, Long> {

    Optional<Tag> findBySlug(String slug);

    boolean existsBySlug(String slug);

    @Query("SELECT count(t) > 0 FROM Tag t WHERE lower(t.name) = lower(:name) AND t.id <> :selfId")
    boolean existsNameExcept(@Param("name") String name, @Param("selfId") Long selfId);

    /** The ones that can be chosen, in the order of the chips. */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.event.dto.TagDto(t.slug, t.name)
        FROM Tag t WHERE t.active = true ORDER BY t.position, t.name
        """)
    List<TagDto> findActive(Limit limit);

    /** Every tag for the panel, the active ones first, with how many events have each one. */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.event.dto.AdminTagDto(t.slug, t.name, t.position, t.active,
            (SELECT count(e) FROM Event e JOIN e.tags et WHERE et = t))
        FROM Tag t ORDER BY t.active DESC, t.position, t.name
        """)
    List<AdminTagDto> findAllForAdmin(Limit limit);

    @Query(value = "SELECT count(*) FROM event_tags WHERE tag_id = :tagId", nativeQuery = true)
    long countEvents(@Param("tagId") Long tagId);

    List<Tag> findBySlugIn(Collection<String> slugs);

    @Query("SELECT coalesce(max(t.position), 0) FROM Tag t")
    int maxPosition();
}
