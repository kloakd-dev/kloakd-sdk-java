package dev.kloakd.sdk;

import dev.kloakd.sdk.errors.ApiException;
import dev.kloakd.sdk.errors.CrawlerTaskNotRunException;
import dev.kloakd.sdk.http.HttpTransport;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static dev.kloakd.sdk.TestHelpers.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Fetchyr's 503 for a task no crawler ran (kobe-scraper
 * modules/fetchyr/router.py {@code _not_run}, GAP-R1W-453): {@code detail}
 * is an object {@code {"error": "crawler_task_not_run", "reason", "message"}}.
 */
class CrawlerTaskNotRunTest {

    private static final String MSG = "No crawler was free to run this request; try again shortly";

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

    private void call(String route) {
        switch (route) {
            case "fetchyr/authenticate" -> client.fetchyr().authenticate("acme", "https://example.com/login");
            case "fetchyr/form/detect" -> client.fetchyr().detectForms("https://example.com/", null);
            default -> client.fetchyr().fillForm("https://example.com/", Map.of("q", "x"), null);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"fetchyr/authenticate", "fetchyr/form/detect", "fetchyr/form/fill"})
    void objectDetail_readsMessageAndReason(String route) {
        routes.json("POST " + route, 503, Map.of("detail", Map.of(
                "error", "crawler_task_not_run", "reason", "no_crawler_free", "message", MSG)));

        var ex = assertThrows(CrawlerTaskNotRunException.class, () -> call(route));

        assertInstanceOf(ApiException.class, ex);
        assertEquals(503, ex.getStatusCode());
        assertEquals("crawler_task_not_run", ex.getCode());
        assertEquals("no_crawler_free", ex.getReason());
        assertEquals(MSG, ex.getMessage());
        assertFalse(HttpTransport.isRetryable("POST", ex), "a POST is not sent again");
    }

    @Test
    void stringDetail_isStillAnApiExceptionWithItsText() {
        routes.json("POST fetchyr/authenticate", 503, Map.of("detail", "authenticate did not run on a crawler"));

        var ex = assertThrows(ApiException.class, () -> call("fetchyr/authenticate"));

        assertFalse(ex instanceof CrawlerTaskNotRunException);
        assertEquals(503, ex.getStatusCode());
        assertEquals("authenticate did not run on a crawler", ex.getMessage());
    }
}
