package io.github.yagogefaell.asaltamontes.recommendation;

import java.util.List;

import org.springframework.stereotype.Service;

import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.recommendation.CommunityRecommendationRepository.Scored;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.dto.UserSearchDto;
import lombok.RequiredArgsConstructor;

/** Scored recommendations (T32). The score and the reason are never part of the answer. */
@Service
@RequiredArgsConstructor
public class RecommendationService {

    private final CommunityRecommendationRepository communities;
    private final UserRecommendationRepository userRecommendations;
    private final RecommendationProperties properties;
    private final UserActionLimiter limiter;
    private final ScoreCursorCodec cursors;

    public CursorPageDto<CommunitySearchDto> communities(UserAccount user, Integer limit, String cursor) {
        limiter.recommendations(user.getId());
        ScoreCursor decoded = cursors.decode(cursor, ScoreCursor.COMMUNITY);
        int size = limit == null ? properties.getDefaultLimit() : Math.max(1, Math.min(limit, properties.getMaxLimit()));
        List<Scored> rows = communities.recommend(user.getId(), decoded, size + 1);
        boolean more = rows.size() > size;
        List<Scored> page = more ? rows.subList(0, size) : rows;
        String next = null;
        if (more) {
            Scored last = page.get(page.size() - 1);
            next = cursors.encode(ScoreCursor.COMMUNITY, last.score(), last.community().id());
        }
        return new CursorPageDto<>(page.stream().map(Scored::community).toList(), next);
    }

    public CursorPageDto<UserSearchDto> users(UserAccount user, Integer limit, String cursor) {
        limiter.recommendations(user.getId());
        ScoreCursor decoded = cursors.decode(cursor, ScoreCursor.USER);
        int size = limit == null ? properties.getDefaultLimit() : Math.max(1, Math.min(limit, properties.getMaxLimit()));
        List<UserRecommendationRepository.Scored> rows = userRecommendations.recommend(user.getId(), decoded, size + 1);
        boolean more = rows.size() > size;
        List<UserRecommendationRepository.Scored> page = more ? rows.subList(0, size) : rows;
        String next = null;
        if (more) {
            UserRecommendationRepository.Scored last = page.get(page.size() - 1);
            next = cursors.encode(ScoreCursor.USER, last.score(), last.user().username());
        }
        return new CursorPageDto<>(page.stream().map(UserRecommendationRepository.Scored::user).toList(), next);
    }
}
