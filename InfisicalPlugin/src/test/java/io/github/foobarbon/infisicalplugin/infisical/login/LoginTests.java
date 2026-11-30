package io.github.foobarbon.infisicalplugin.infisical.login;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

public class LoginTests {

    private static final String CALLBACK_URL = "http://127.0.0.1:" + 8010;

    private final TokenManager tokenManager = TokenManager.getInstance();
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private LoginCallBackServer server;

    @AfterEach
    void tearDown() {
        // Tests that don't reach the success path (OPTIONS, malformed body) would otherwise
        // leave the fixed port 8010 bound for the next test.
        LoginCallBackServer.stopServer();
        server = null;
    }

    private void startFreshServer() throws IOException {
        server = new LoginCallBackServer(tokenManager);
        server.startServer();
    }

    // Collects tokens instead of writing them to PasswordSafe, which needs a running Application.
    private final List<String> storedTokens = new CopyOnWriteArrayList<>();

    private void startServerWithTokenSink() throws IOException {
        server = new LoginCallBackServer(storedTokens::add, LoginCallBackServer.DEFAULT_TIMEOUT);
        server.startServer();
    }

    private HttpResponse<String> post(String body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(CALLBACK_URL))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(CALLBACK_URL + path)).GET().build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void awaitPortFree() throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000;
        while (!isPortFree()) {
            assertTrue(System.currentTimeMillis() < deadline, "callback server did not stop");
            Thread.sleep(50);
        }
    }

    @Test
    void get_two_times_token() {
        TokenManager first = TokenManager.getInstance();
        TokenManager second = TokenManager.getInstance();

        assertSame(first, second);
    }

    @Test
    void optionsRequest_returnsCorsHeaders() throws IOException, InterruptedException {
        startFreshServer();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(CALLBACK_URL))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());

        assertEquals(200, response.statusCode());
        assertEquals("*", response.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        assertEquals("POST, OPTIONS", response.headers().firstValue("Access-Control-Allow-Methods").orElse(null));
        assertEquals("Content-Type", response.headers().firstValue("Access-Control-Allow-Headers").orElse(null));
        assertEquals("true", response.headers().firstValue("Access-Control-Allow-Private-Network").orElse(null));
        assertFalse(isPortFree(), "a preflight must not end the login");
    }

    @Test
    void postWithValidJson_storesTokenAndBrowserReceivesSuccessResponse() throws Exception {
        startServerWithTokenSink();

        HttpResponse<String> response = post("{\"JTWToken\":\"abc.def.ghi\",\"email\":\"user@example.com\"}");

        // The Infisical web app treats anything but a successful response (incl. a missing CORS
        // header) as "Unable to reach CLI" and shows its copy-the-token fallback.
        assertEquals(200, response.statusCode());
        assertEquals("Login Successful! You can close this window.", response.body());
        assertEquals("*", response.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        assertEquals(List.of("abc.def.ghi"), storedTokens);
    }

    @Test
    void serverStopsAfterSuccessfulPost_portIsFreeAgain() throws Exception {
        startServerWithTokenSink();

        post("{\"JTWToken\":\"abc.def.ghi\"}");

        awaitPortFree();
    }

    @Test
    void strayGetRequest_isRejectedAndDoesNotEndTheLogin() throws Exception {
        startServerWithTokenSink();

        HttpResponse<String> favicon = get("/favicon.ico");
        assertEquals(405, favicon.statusCode());
        assertFalse(isPortFree(), "a stray GET must not stop the callback server");

        HttpResponse<String> callback = post("{\"JTWToken\":\"abc.def.ghi\"}");
        assertEquals(200, callback.statusCode());
        assertEquals(List.of("abc.def.ghi"), storedTokens);
    }

    @Test
    void postWithMalformedJson_returns400AndKeepsWaiting() throws Exception {
        startServerWithTokenSink();

        HttpResponse<String> response = post("not-json");

        assertEquals(400, response.statusCode());
        assertTrue(storedTokens.isEmpty());
        assertFalse(isPortFree(), "a malformed callback must not end the login");
    }

    @Test
    void postWithoutToken_returns400AndStoresNothing() throws Exception {
        startServerWithTokenSink();

        HttpResponse<String> response = post("{\"email\":\"user@example.com\"}");

        assertEquals(400, response.statusCode());
        assertTrue(storedTokens.isEmpty());
    }

    @Test
    void tokenCannotBeStored_returns500SoTheBrowserOffersTheTokenForCopying() throws Exception {
        server = new LoginCallBackServer(token -> {
            throw new IllegalStateException("PasswordSafe unavailable");
        }, LoginCallBackServer.DEFAULT_TIMEOUT);
        server.startServer();

        HttpResponse<String> response = post("{\"JTWToken\":\"abc.def.ghi\"}");

        assertEquals(500, response.statusCode());
        assertFalse(isPortFree(), "the login can still be retried while the server waits");
    }

    @Test
    void readToken_acceptsInfisicalPayloadAndRejectsEverythingElse() {
        assertEquals("abc", LoginCallBackServer.readToken(bytes("{\"JTWToken\":\"abc\",\"email\":\"a@b.c\"}")));
        assertNull(LoginCallBackServer.readToken(bytes("")));
        assertNull(LoginCallBackServer.readToken(bytes("not-json{")));
        assertNull(LoginCallBackServer.readToken(bytes("[1,2]")));
        assertNull(LoginCallBackServer.readToken(bytes("{\"JTWToken\":null}")));
        assertNull(LoginCallBackServer.readToken(bytes("{\"JTWToken\":{\"nested\":1}}")));
        assertNull(LoginCallBackServer.readToken(bytes("{\"JTWToken\":\"  \"}")));
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void startServerTwice_replacesTheWaitingServerInsteadOfFailingToBind() throws IOException {
        startFreshServer();

        assertDoesNotThrow(() -> new LoginCallBackServer(tokenManager).startServer());
    }

    @Test
    void serverStopsAfterTimeout_portIsFreeAgain() throws IOException, InterruptedException {
        server = new LoginCallBackServer(tokenManager, Duration.ofMillis(200));
        server.startServer();

        awaitPortFree();
    }

    @Test
    void portUsedByAnotherProcess_throwsBindException() throws IOException {
        try (ServerSocket foreign = new ServerSocket(8010, 0, InetAddress.getByName("127.0.0.1"))) {
            assertThrows(BindException.class, () -> new LoginCallBackServer(tokenManager).startServer());
        }
    }

    private static boolean isPortFree() {
        try (ServerSocket probe = new ServerSocket(8010, 0, InetAddress.getByName("127.0.0.1"))) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    // The following are blocked, not missing - do not add @Test back without first solving
    // the root cause:
    //
    // TokenManager.setTokenInKeypass/getTokenFromKeypass/clearKeypass all call
    // PasswordSafe.getInstance(), which requires a running IntelliJ Platform Application.
    // Plain JUnit 5 tests in this module do not start one, even though the Gradle test task
    // runs inside `.intellijPlatform/sandbox/...` (that only wires up classpath/logging, not
    // a real Application). Confirmed by running this suite: every call into those three
    // TokenManager methods throws NullPointerException.
    //
    // build.gradle.kts already declares `testFramework(TestFrameworkType.Platform)`, but that
    // alone doesn't pull in the JUnit 5 fixture API (`com.intellij.testFramework.junit5.*`,
    // e.g. @TestApplication) - that class exists in the IDE's bundled lib/testFramework.jar
    // but was not resolvable on this project's test compile classpath when tried.
    //
    // Blocked test cases, to write once a real Application is available in tests:
    // - removedListener_isNotNotified
    // - activeListener_receivesToken
    // - multipleListeners_allReceiveToken
    // - clearKeypass_notifiesWithNull
    // (The callback server's POST path is covered above through an injected token sink, which
    // bypasses TokenManager; only the TokenManager -> PasswordSafe wiring itself is untested.)

    // buildLoginUrl() in LoginUser is private and static, so it isn't reachable from a test
    // in this package either. Testing it would require making it package-private or
    // extracting it into its own class - worth discussing before changing production code
    // just for testability.
}
