package dev.kloakd.sdk;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.kloakd.sdk.errors.ApprovalRequiredException;
import dev.kloakd.sdk.errors.BrowserStepException;
import dev.kloakd.sdk.modules.BrowserNamespace;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/** 0.9.0: browser sessions and KloakdPage. */
class BrowserTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PREFIX = "/api/v1/organizations/" + TestHelpers.TEST_ORG_ID + "/browser/sessions";

    private MockWebServer server;
    private final List<Map<String, Object>> steps = new CopyOnWriteArrayList<>();
    private final List<Map<String, Object>> opens = new CopyOnWriteArrayList<>();
    private final List<String> seen = new CopyOnWriteArrayList<>();
    private volatile Map<String, Object> nextAnswer;

    @BeforeEach
    void setUp() throws Exception {
        server = TestHelpers.startServer();
        server.setDispatcher(new Dispatcher() {
            @Override
            @SuppressWarnings("unchecked")
            public MockResponse dispatch(RecordedRequest r) {
                String path = r.getPath().split("\\?")[0];
                String raw = r.getBody().readUtf8();
                seen.add(r.getMethod() + " " + path.replace(PREFIX, "S"));
                try {
                    Map<String, Object> body = raw.isEmpty() ? Map.of() : MAPPER.readValue(raw, Map.class);
                    Object out;
                    if (r.getMethod().equals("POST") && path.equals(PREFIX)) {
                        opens.add(body);
                        out = Map.of("session_id", "s1", "status", "starting",
                                "connect_url", "wss://api.kloakd.dev/api/v1/browser/sessions/s1/cdp?token=t");
                    } else if (r.getMethod().equals("GET") && path.equals(PREFIX + "/s1")) {
                        out = Map.of("session_id", "s1", "status", "ready",
                                "page", Map.of("url", "https://shop.test/", "title", "Shop"));
                    } else if (r.getMethod().equals("POST") && path.equals(PREFIX + "/s1/actions")) {
                        steps.add(body);
                        if (nextAnswer != null) {
                            out = nextAnswer;
                            nextAnswer = null;
                        } else {
                            var look = new java.util.HashMap<String, Object>(Map.of("url", "https://shop.test/after", "title", "After"));
                            if (Boolean.TRUE.equals(body.get("screenshot"))) {
                                look.put("screenshot", Base64.getEncoder().encodeToString("PNG!".getBytes()));
                            }
                            if (Boolean.TRUE.equals(body.get("markdown"))) look.put("markdown", "# After");
                            out = Map.of("ok", true, "page", look);
                        }
                    } else if (r.getMethod().equals("DELETE") && path.equals(PREFIX + "/s1")) {
                        out = Map.of("session_id", "s1", "status", "closed");
                    } else {
                        return new MockResponse().setResponseCode(404).setBody("{\"detail\":\"Not Found\"}");
                    }
                    return new MockResponse().setResponseCode(200).addHeader("Content-Type", "application/json")
                            .setBody(MAPPER.writeValueAsString(out));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        });
    }

    @AfterEach
    void tearDown() throws Exception { server.shutdown(); }

    @Test
    void pageOpensWaitsAndActsLikePlaywright() {
        var client = TestHelpers.client(server);
        var opts = new BrowserNamespace.OpenOptions().country("us").cdp(true).cdpProtected(true)
                .waitFor(Duration.ofSeconds(10));
        String text;
        byte[] png;
        try (var page = client.browser().page("https://shop.test/", opts)) {
            assertEquals("Shop", page.title());
            assertEquals("https://shop.test/", page.url());
            assertNotNull(page.state().get("connect_url"), "connect_url kept while waiting");
            page.fill("input[name=q]", "oolong");
            page.click(BrowserNamespace.ref(4));
            page.press("#q", "Enter");
            assertEquals(List.of("Large"), page.selectOption("select#size", "Large"));
            page.waitForTimeout(10);
            text = page.text();
            png = page.screenshot();
            assertEquals("After", page.title());
        }
        assertEquals(Map.of("start_url", "https://shop.test/", "country", "us", "cdp", true, "cdp_protected", true),
                opens.get(0));
        assertEquals(List.of(
                Map.of("action", "type", "selector", "input[name=q]", "text", "oolong", "clear", true),
                Map.of("action", "click", "ref", 4),
                Map.of("action", "type", "selector", "#q", "text", "", "clear", false),
                Map.of("action", "press", "key", "Enter"),
                Map.of("action", "select", "selector", "select#size", "value", "Large"),
                Map.of("action", "wait", "seconds", 0.1),
                Map.of("action", "observe", "markdown", true),
                Map.of("action", "observe", "screenshot", true)), steps);
        assertEquals("# After", text);
        assertEquals("PNG!", new String(png));
        assertEquals("DELETE S/s1", seen.get(seen.size() - 1), "closing the page ends the session");
    }

    @Test
    void aFailedStepAndAnApprovalAreTypedExceptions() {
        var browser = TestHelpers.client(server).browser();
        nextAnswer = Map.of("ok", false, "error", "no element matches", "page", Map.of("url", "u"));
        var e = assertThrows(BrowserStepException.class,
                () -> browser.step("s1", "click", Map.of("selector", "text=Nope")));
        assertTrue(e.getMessage().contains("no element"));
        assertEquals("u", e.getPage().get("url"));
        assertEquals("step_failed", e.getCode());

        nextAnswer = Map.of("ok", false, "needs_approval", Map.of("approval_id", "ap1", "kind", "delete"));
        var a = assertThrows(ApprovalRequiredException.class,
                () -> browser.step("s1", "click", Map.of("selector", "text=Delete account")));
        assertEquals("ap1", a.getApprovalId());
        assertEquals("needs_approval", a.getCode());
        // Once approved, the same step goes again with approval_id.
        browser.step("s1", "click", Map.of("selector", "text=Delete account", "approval_id", a.getApprovalId()));
        assertEquals(Map.of("action", "click", "selector", "text=Delete account", "approval_id", "ap1"),
                steps.get(steps.size() - 1));
    }
}
