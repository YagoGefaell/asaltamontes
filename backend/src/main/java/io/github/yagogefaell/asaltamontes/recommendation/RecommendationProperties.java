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
    private double communityProximityWeight = 30;
    /** Communities: ln(1 + 2 posts + 3 events + messages / 20), relative to the most active candidate. */
    private double communityActivityWeight = 27.5;
    /** Communities: followed members (up to 5). */
    private double communityCircleWeight = 22.5;
    /** Communities: ln(1 + members); x0.2 when there is no activity (big and dead scores little). */
    private double communitySizeWeight = 10;

    /** Users: people followed by people she follows (up to 5). */
    private double userCircleWeight = 35;
    /** Users: communities shared, neither banned (up to 3). */
    private double userSharedCommunitiesWeight = 25;
    /** Users: same city. */
    private double userCityWeight = 20;
    /** Users: same running level. */
    private double userLevelWeight = 10;
    /** Users: ln(1 + followers), relative to the most followed candidate. */
    private double userFollowersWeight = 10;
    /** Users: cap on the follower-of-follower edges read, so a very connected user cannot make the query heavy. */
    private int userEdgeLimit = 5000;
    /** Users: candidates taken per shared community (the most followed). */
    private int userPerCommunityLimit = 20;
    /** Users: candidates taken from her city (the most followed). */
    private int userLocalLimit = 100;
}
