package dev.kloakd.sdk;

import dev.kloakd.sdk.models.CrawlResult;
import dev.kloakd.sdk.models.PageNode;
import dev.kloakd.sdk.models.ResourceCounts;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.kloakd.sdk.TestHelpers.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A crawl's resource counts (GAP-SDK-31), against kobe-scraper main
 * 3ea9db55: {@code CrawlStatusResponse.resource_bytes} and
 * {@code blocked_requests} (modules/webgrph/router.py:197-198) and the same
 * two on each page node's {@code metadata} ({@code NodeMetadata}, :112-113,
 * filled at :1426-1427): maps of request category to number, null when not
 * reported.
 */
class CrawlResourceCountsTest {

    private static final Duration FAST = Duration.ofMillis(1);
    private static final Duration SHORT = Duration.ofSeconds(5);
    /** {@code outside_pages}: on the status only (kobe-scraper a91d6788 modules/webgrph/module.py:1275). */
    private static final Map<String, Object> RESOURCE_BYTES =
            Map.of("document", 52340, "script", 310200, "data", 4100, "outside_pages", 34909);
    private static final Map<String, Object> BLOCKED = Map.of("images", 41, "fonts", 6, "tracking", 12);

    private MockWebServer server;
    private Kloakd client;
    private Routes routes;

    @BeforeEach
    void setUp() throws Exception {
        server = startServer();
        routes = routes(server);
        client = client(server);
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    private static Map<String, Object> status(Map<String, Object> more) {
        var m = new HashMap<String, Object>();
        m.put("crawl_id", "c1");
        m.put("status", "completed");
        m.put("organization_id", TEST_ORG_ID);
        m.put("total_pages", 1);
        m.put("max_depth_reached", 0);
        m.put("error", null);
        m.putAll(more);
        return m;
    }

    private void pages(Map<String, Object> metadata) {
        routes.json("GET webgrph/crawl/c1/pages", 200, Map.of("crawl_id", "c1", "total", 1, "nodes", List.of(
                Map.of("id", "n1", "url", "https://example.com/", "depth", 0, "category", "page",
                        "children_urls", List.of(), "metadata", metadata))));
    }

    @Test
    void waitForCrawl_readsTheCountsOnTheResultAndItsPages() {
        routes.json("GET webgrph/crawl/c1", 200,
                status(Map.of("resource_bytes", RESOURCE_BYTES, "blocked_requests", BLOCKED)));
        pages(Map.of("title", "Home", "fetch_status", "fetched",
                "resource_bytes", Map.of("document", 52340, "script", 310200),
                "blocked_requests", Map.of("images", 41)));

        CrawlResult r = client.webgrph().waitForCrawl("c1", FAST, SHORT);
        assertEquals(Map.of("document", 52340, "script", 310200, "data", 4100, "outside_pages", 34909), r.resourceBytes());
        assertEquals(Map.of("images", 41, "fonts", 6, "tracking", 12), r.blockedRequests());
        PageNode page = r.pages().get(0);
        assertEquals(Map.of("document", 52340, "script", 310200), page.resourceBytes());
        assertEquals(Map.of("images", 41), page.blockedRequests());
    }

    @Test
    void countsNotReportedAreNull() {
        var bare = status(Map.of());
        bare.put("resource_bytes", null);
        routes.json("GET webgrph/crawl/c1", 200, bare);
        pages(Map.of("title", "Home"));

        CrawlResult r = client.webgrph().waitForCrawl("c1", FAST, SHORT);
        assertNull(r.resourceBytes());
        assertNull(r.blockedRequests());
        assertNull(r.pages().get(0).resourceBytes());
        assertNull(r.pages().get(0).blockedRequests());
        assertNull(new PageNode("n", "u", null, 0, "page", null, List.of(), null).resourceBytes());
        assertEquals(new ResourceCounts(null, null), ResourceCounts.from(null));
    }
}
