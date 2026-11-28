package dev.kloakd.sdk.models;

import java.util.List;
import java.util.Map;

/**
 * A page in a crawl's hierarchy (an entry of {@code webgrph/crawl/{id}/pages}).
 *
 * @param id node ID
 * @param url the page's URL
 * @param parentUrl the linking page's URL, or null for the root
 * @param depth depth from the root
 * @param category the page's category
 * @param title page title, or null
 * @param children URLs this page links to
 * @param metadata the node's metadata ({@code title}, {@code is_navigation},
 *                 {@code is_api_node}, {@code is_grouping}, {@code fetch_status},
 *                 {@code fetch_error}, {@code resource_bytes}, {@code blocked_requests}, ...)
 */
public record PageNode(
        String id,
        String url,
        String parentUrl,
        int depth,
        String category,
        String title,
        List<String> children,
        Map<String, Object> metadata
) {
    /**
     * Whether this node is a grouping folder of the displayed hierarchy
     * ({@code metadata.is_grouping}), not a fetched page. The pages route
     * returns these only with {@code include_grouping=true}.
     */
    public boolean isGrouping() {
        return metadata != null && Boolean.TRUE.equals(metadata.get("is_grouping"));
    }

    /**
     * Whether the crawl fetched this page ({@code metadata.fetch_status}):
     * {@code fetched}, {@code unfetched} (found, not fetched: the crawl
     * stopped first or the fetch failed) or {@code not_requested}; null when
     * the API did not say.
     */
    public String fetchStatus() {
        return metadata != null && metadata.get("fetch_status") instanceof String s ? s : null;
    }

    /** Why the page was not fetched ({@code metadata.fetch_error}), or null. */
    public String fetchError() {
        return metadata != null && metadata.get("fetch_error") instanceof String s ? s : null;
    }

    /**
     * What fetching the page weighed, in bytes by request category
     * ({@code metadata.resource_bytes}; see {@link ResourceCounts}), every
     * attempt's, failed ones included; null when not reported.
     */
    public Map<String, Integer> resourceBytes() {
        return ResourceCounts.from(metadata).resourceBytes();
    }

    /**
     * The requests the job's {@code include_resources} blocked, by category
     * ({@code metadata.blocked_requests}); null when not reported.
     */
    public Map<String, Integer> blockedRequests() {
        return ResourceCounts.from(metadata).blockedRequests();
    }
}
