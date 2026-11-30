package io.github.foobarbon.infisicalplugin.infisical.login;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.net.InetSocketAddress;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class LoginCallBackServer {
    public final int PORT = 8010;
    // If the browser login is never completed, the server would otherwise keep port 8010 bound
    // until the IDE is closed, and every further login (also from other IDEs) fails with a BindException.
    public static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(5);

    private static final Object LOCK = new Object();
    // Daemon thread, so a pending timeout never keeps the JVM (or a test run) alive.
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "Infisical login callback timeout");
        thread.setDaemon(true);
        return thread;
    });
    private static HttpServer server;
    private static ScheduledFuture<?> timeoutTask;

    // Where a received token goes. In the IDE this is TokenManager (PasswordSafe); tests pass their
    // own sink, because PasswordSafe needs a running IntelliJ Application.
    private final Consumer<String> tokenSink;
    private final Duration timeout;

    public LoginCallBackServer(TokenManager tokenManager) {
        this(tokenManager, DEFAULT_TIMEOUT);
    }

    LoginCallBackServer(TokenManager tokenManager, Duration timeout) {
        this(tokenManager::setTokenInKeypass, timeout);
    }

    LoginCallBackServer(Consumer<String> tokenSink, Duration timeout) {
        this.tokenSink = tokenSink;
        this.timeout = timeout;
    }

    /**
     * Starts the callback server, replacing one that is still waiting from an earlier login.
     * It stops itself after a successful callback or after the timeout.
     *
     * @throws java.net.BindException if the port is used by another process (e.g. another IDE
     *                                 that is still waiting for a browser login)
     */
    public void startServer() throws IOException {
        stopServer();
        synchronized (LOCK) {
            HttpServer started = HttpServer.create(new InetSocketAddress("127.0.0.1", PORT), 0);
            started.createContext("/", this::handle);
            started.setExecutor(null);
            started.start();
            server = started;
            timeoutTask = TIMER.schedule(() -> stopIfCurrent(started), timeout.toMillis(), TimeUnit.MILLISECONDS);
        }
    }

    /** Stops the callback server if one is running and frees the port. */
    public static void stopServer() {
        HttpServer toStop;
        synchronized (LOCK) {
            toStop = detachServer();
        }
        stop(toStop);
    }

    // A timeout from an earlier login must not stop a server that was started again since then.
    private static void stopIfCurrent(HttpServer expected) {
        HttpServer toStop = null;
        synchronized (LOCK) {
            if (server == expected) {
                toStop = detachServer();
            }
        }
        stop(toStop);
    }

    private static HttpServer detachServer() {
        if (timeoutTask != null) {
            timeoutTask.cancel(false);
            timeoutTask = null;
        }
        HttpServer detached = server;
        server = null;
        return detached;
    }

    // Called outside LOCK: HttpServer.stop() waits for the dispatcher thread, which may itself be
    // in handle() waiting for LOCK (timeout firing during a callback) - that would deadlock.
    private static void stop(HttpServer toStop) {
        if (toStop != null) {
            toStop.stop(0);
        }
    }

    /**
     * Handles the browser's requests. Only a POST that delivers a token ends the login; everything
     * else (CORS preflight, stray GETs like /favicon.ico, malformed bodies) is answered and the
     * server keeps waiting for the real callback.
     */
    public void handle(HttpExchange exchange) throws IOException {
        boolean loginCompleted = false;
        try {
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            switch (exchange.getRequestMethod()) {
                case "OPTIONS" -> {
                    exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "POST, OPTIONS");
                    exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
                    // Chrome's Private Network Access check: a public HTTPS page (the Infisical web app)
                    // may only call 127.0.0.1 if the preflight explicitly allows it.
                    exchange.getResponseHeaders().set("Access-Control-Allow-Private-Network", "true");
                    exchange.sendResponseHeaders(200, -1);
                }
                case "POST" -> loginCompleted = handleTokenPost(exchange);
                default -> {
                    exchange.getResponseHeaders().set("Allow", "POST, OPTIONS");
                    sendText(exchange, 405, "Method not allowed.");
                }
            }
        } finally {
            // Closing the exchange is what actually flushes the response to the browser.
            exchange.close();
        }
        if (loginCompleted) {
            // The Infisical page shows its "Unable to reach CLI, copy the token" fallback whenever this
            // POST fails, so the response must reach the browser before the server goes away.
            // Stop asynchronously, after the exchange has been closed (= response flushed).
            HttpServer handledBy = exchange.getHttpContext().getServer();
            TIMER.execute(() -> stopIfCurrent(handledBy));
        }
    }

    private boolean handleTokenPost(HttpExchange exchange) throws IOException {
        String token = readToken(exchange.getRequestBody().readAllBytes());
        if (token == null) {
            sendText(exchange, 400, "Login callback did not contain a token.");
            return false;
        }
        try {
            tokenSink.accept(token);
        } catch (RuntimeException e) {
            // A non-2xx status makes the Infisical page offer the token for copying, which is
            // exactly right when the IDE could not store it.
            sendText(exchange, 500, "The IDE could not store the login token.");
            return false;
        }
        sendText(exchange, 200, "Login Successful! You can close this window.");
        return true;
    }

    /** Returns the token from the callback body, or null if the body is not the expected JSON. */
    static String readToken(byte[] body) {
        try {
            JsonElement parsed = JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return null;
            }
            JsonElement token = parsed.getAsJsonObject().get("JTWToken"); // sic: Infisical's field name
            if (token == null || !token.isJsonPrimitive()) {
                return null;
            }
            String value = token.getAsString();
            return value.isBlank() ? null : value;
        } catch (JsonParseException e) {
            return null;
        }
    }

    private static void sendText(HttpExchange exchange, int status, String message) throws IOException {
        byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}