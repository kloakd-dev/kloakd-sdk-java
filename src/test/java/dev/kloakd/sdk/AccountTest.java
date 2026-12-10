package dev.kloakd.sdk;

import dev.kloakd.sdk.errors.AuthenticationException;
import dev.kloakd.sdk.models.Usage;
import dev.kloakd.sdk.models.WhoAmI;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.*;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static dev.kloakd.sdk.TestHelpers.*;
import static org.junit.jupiter.api.Assertions.*;

/** whoami(), usage() and Builder#buildFromApiKey (SDK end-to-end test, 10 Dec 2026; GAP-SDK-38). */
class AccountTest {

    private static final Map<String, Object> ME = Map.of(
            "organization_id", TEST_ORG_ID, "organization_slug", "acme-org", "organization_name", "Acme",
            "plan_tier", "pro", "entitled_modules", List.of("evadr", "webgrph"), "credential", "api_key");

    private static Map<String, Object> used() {
        var m = new HashMap<String, Object>();
        m.put("tier", "pro");
        m.put("allowed", true);
        m.put("reason", null);
        m.put("period_start", "2026-12-04T22:34:20+00:00");
        m.put("period_end", "2027-01-04T22:34:20+00:00");
        m.put("gb_used", 0.000768);
        m.put("gb_limit", 10.0);
        m.put("gb_remaining", 9.999232);
        m.put("gb_pct", 0.0);
        m.put("topup_gb_remaining", 0.0);
        m.put("by_kind_bytes", Map.of("crawl", 727459, "fetch", 12551));
        m.put("periods", List.of(Map.of("period_start", "2026-12-04T22:34:20+00:00",
                "period_end", "2027-01-04T22:34:20+00:00", "gb_used", 0.000768)));
        return m;
    }

    private MockWebServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    private RecordedRequest next() throws InterruptedException {
        return server.takeRequest(5, TimeUnit.SECONDS);
    }

    @Test
    void whoamiReadsTheOrganisationFromTheApiRoot() throws Exception {
        enqueue(server, 200, ME);
        WhoAmI me = client(server).whoami();
        assertEquals("/api/v1/auth/whoami", next().getPath());
        assertEquals(TEST_ORG_ID, me.organizationId());
        assertEquals("pro", me.planTier());
        assertEquals("api_key", me.credential());
        assertEquals(List.of("evadr", "webgrph"), me.entitledModules());
        assertEquals("acme-org", me.organizationSlug());
    }

    @Test
    void usageReadsThePeriod() throws Exception {
        enqueue(server, 200, used());
        Usage u = client(server).usage();
        assertEquals("/api/v1/organizations/" + TEST_ORG_ID + "/activity/usage", next().getPath());
        assertEquals(0.000768, u.gbUsed());
        assertEquals(10.0, u.gbLimit());
        assertTrue(u.allowed());
        assertNull(u.reason());
        assertEquals(727459L, u.byKindBytes().get("crawl"));
        assertEquals(1, u.periods().size());
    }

    @Test
    void anUnlimitedPlanHasNoLimit() throws Exception {
        var body = used();
        body.put("gb_limit", null);
        body.put("gb_remaining", null);
        enqueue(server, 200, body);
        Usage u = client(server).usage();
        assertNull(u.gbLimit());
        assertNull(u.gbRemaining());
    }

    @Test
    void buildFromApiKeyAsksWhoamiWithoutAnOrganisationHeader() throws Exception {
        enqueue(server, 200, ME);
        enqueue(server, 200, used());
        Kloakd c = Kloakd.builder().apiKey(TEST_API_KEY).baseUrl(server.url("/").toString())
                .maxRetries(0).timeout(Duration.ofSeconds(5)).buildFromApiKey();
        assertEquals(TEST_ORG_ID, c.organizationId());
        RecordedRequest who = next();
        assertNull(who.getHeader("X-Kloakd-Organization"));
        assertEquals("Bearer " + TEST_API_KEY, who.getHeader("Authorization"));
        c.usage();
        assertEquals(TEST_ORG_ID, next().getHeader("X-Kloakd-Organization"));
    }

    @Test
    void aBadKeyThrowsAuthenticationException() {
        enqueue(server, 401, Map.of("detail", Map.of("error", "invalid_api_key", "message", "Invalid API key")));
        assertThrows(AuthenticationException.class, () -> Kloakd.builder().apiKey("sk-live-nope")
                .baseUrl(server.url("/").toString()).maxRetries(0).buildFromApiKey());
        assertThrows(IllegalArgumentException.class, () -> Kloakd.builder().buildFromApiKey());
    }
}
