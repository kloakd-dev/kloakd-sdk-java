package dev.kloakd.sdk.models;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a crawl's fetches weighed and what its extras setting blocked, read
 * from a crawl status ({@code GET webgrph/crawl/{id}}) or a page node's
 * {@code metadata} (kobe-scraper modules/webgrph/router.py
 * {@code CrawlStatusResponse} and {@code NodeMetadata}).
 *
 * @param resourceBytes   bytes fetched by request category ({@code document}, {@code script},
 *                        {@code data}, {@code images}, {@code media}, {@code fonts},
 *                        {@code stylesheets}, {@code tracking}), every attempt's, failed ones
 *                        included; a crawl status also has {@code outside_pages} (the crawl's
 *                        requests that belong to no page), a page node never; null when not
 *                        reported
 * @param blockedRequests the requests {@code include_resources} blocked, by category; null when
 *                        not reported
 */
public record ResourceCounts(Map<String, Integer> resourceBytes, Map<String, Integer> blockedRequests) {

    /** Read {@code resource_bytes} and {@code blocked_requests} from a status or metadata map. */
    public static ResourceCounts from(Map<String, Object> m) {
        if (m == null) return new ResourceCounts(null, null);
        return new ResourceCounts(counts(m.get("resource_bytes")), counts(m.get("blocked_requests")));
    }

    private static Map<String, Integer> counts(Object value) {
        if (!(value instanceof Map<?, ?> raw)) return null;
        var out = new LinkedHashMap<String, Integer>();
        for (var e : raw.entrySet()) {
            if (e.getValue() instanceof Number n) out.put(String.valueOf(e.getKey()), n.intValue());
        }
        return Collections.unmodifiableMap(out);
    }
}
