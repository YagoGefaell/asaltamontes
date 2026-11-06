package io.github.yagogefaell.asaltamontes.recommendation;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/**
 * Weights and limits of the recommendations (T32, asaltamontes.recommendations.*). Weights are relative: each signal
 * is a number between 0 and 1 multiplied by its weight, so they can be tuned without touching the code.
 * The "verified" signal (T33) is added with its own weight when that task lands.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "asaltamontes.recommendations")
public class RecommendationProperties {

    /** How often the activity aggregates are refreshed. */
    private int statsRefreshMinutes = 15;
    /** Candidates kept by activity and by size, besides the local ones and those with followed members. */
    private int candidateLimit = 200;
    private int defaultLimit = 10;
    private int maxLimit = 30;

    /** Communities: same city = 1, same province = 0.4. */
    private double communityProximityWeight = 20;
    /** Communities: ln(1 + 2 posts + 3 events + messages / 20), relative to the most active candidate. */
    private double communityActivityWeight = 20;
    /** Communities: followed members (up to 5). */
    private double communityCircleWeight = 15;
    /** Communities: ln(1 + members); x0.2 when there is no activity (big and dead scores little). */
    private double communitySizeWeight = 5;
    /** Communities (T32g): quedadas of the community she went to or goes to (up to 3). */
    private double communityWentWeight = 20;
    /** Communities (T32g): it runs her kind of quedada (half) and her level (half). */
    private double communityAffinityWeight = 10;
    /** Communities (T32g): Verificada seal (T33). */
    private double communityVerifiedWeight = 5;
    /** Communities (T32g): her likes and comments on its posts (up to 5). */
    private double communityInteractionWeight = 10;
    /** Communities (T32g): how far back what she does counts. */
    private int communityBehaviourWindowDays = 90;

    /** Users: people followed by people she follows (up to 5). */
    private double userCircleWeight = 20;
    /** Users: communities shared, neither banned (up to 3). */
    private double userSharedCommunitiesWeight = 15;
    /** Users: same city. */
    private double userCityWeight = 10;
    /** Users: same running level. */
    private double userLevelWeight = 5;
    /** Users: ln(1 + followers), relative to the most followed candidate. */
    private double userFollowersWeight = 5;
    /** Users (T32f): she follows me and I do not follow her back. */
    private double userFollowsMeWeight = 30;
    /** Users (T32f): quedadas we both go to (up to 3), since {@link #behaviourWindowDays}. */
    private double userEventsTogetherWeight = 25;
    /** Users (T32f): my likes and comments on her profile posts (up to 5), since {@link #behaviourWindowDays}. */
    private double userInteractionWeight = 15;
    /** T32f: how far back what she does (quedadas, likes, comments) counts. */
    private int behaviourWindowDays = 90;
    /** Explorar (T32d): recency, linear from 1 (now) to 0 at {@link #exploreRecencyDays}. */
    private double exploreRecencyWeight = 40;
    /** Explorar (T32d): ln(1 + likes + 2 x comments), relative to the most popular candidate. */
    private double explorePopularityWeight = 25;
    /** Explorar (T32d): the community or the author is in her city. */
    private double exploreProximityWeight = 15;
    /** Explorar (T32d): likes from people she follows (up to 5). */
    private double exploreCircleWeight = 20;
    /** Explorar (T32d): days after which a post gets nothing for being recent. */
    private int exploreRecencyDays = 14;
    /** Explorar (T32d): how many of the most recent photo posts are scored. */
    private int exploreCandidateLimit = 500;
    /** Users: cap on the follower-of-follower edges read, so a very connected user cannot make the query heavy. */
    private int userEdgeLimit = 5000;
    /** Users: candidates taken per shared community (the most followed). */
    private int userPerCommunityLimit = 20;
    /** Users: candidates taken from her city (the most followed). */
    private int userLocalLimit = 100;
}
