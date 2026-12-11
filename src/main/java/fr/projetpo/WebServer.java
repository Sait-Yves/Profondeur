package fr.projetpo;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class WebServer {
    private static final int MAX_REQUEST_BYTES = 16_384;
    private static final int MAX_SESSIONS = 500;
    private static final long SESSION_TTL_MILLIS = TimeUnit.MINUTES.toMillis(60);
    private static final String SESSION_COOKIE = "PROFONDEURS_SESSION";
    private static final Pattern SESSION_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{16,64}$");
    private static final Pattern ASSET_NAME_PATTERN = Pattern.compile("^[a-z0-9_-]+\\.(jpg|jpeg|png|webp|svg)$");
    private static final String INITIAL_STATE_JSON = new WebGameSession().stateJson();

    private final ConcurrentHashMap<String, SessionEntry> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final HttpServer server;
    private final ExecutorService executor;
    private final ScheduledExecutorService cleanupScheduler;

    public WebServer(int port) throws IOException {
        this("0.0.0.0", port);
    }

    public WebServer(String host, int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(host, port), 0);
        executor = Executors.newFixedThreadPool(8);
        server.setExecutor(executor);
        server.createContext("/health", this::handleHealth);
        server.createContext("/api/", this::handleApi);
        server.createContext("/", this::handleStatic);
        cleanupScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "session-cleanup");
            thread.setDaemon(true);
            return thread;
        });
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    public void start() {
        cleanupScheduler.scheduleAtFixedRate(this::evictExpiredSessions, 5, 5, TimeUnit.MINUTES);
        server.start();
    }

    public void stop() {
        server.stop(1);
        cleanupScheduler.shutdownNow();
        executor.shutdownNow();
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            send(exchange, 405, "application/json; charset=utf-8", "{\"error\":\"Méthode non autorisée.\"}", "no-store");
            return;
        }
        send(exchange, 200, "application/json; charset=utf-8", "{\"status\":\"ok\"}", "no-store");
    }

    private void handleApi(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            if ("GET".equals(method) && "/api/state".equals(path)) {
                WebGameSession existing = findSession(exchange);
                String payload = existing != null ? existing.stateJson() : INITIAL_STATE_JSON;
                send(exchange, 200, "application/json; charset=utf-8", payload, "no-store");
                return;
            }
            if (!"POST".equals(method)) {
                send(exchange, 405, "application/json; charset=utf-8", "{\"error\":\"Méthode non autorisée.\"}", "no-store");
                return;
            }

            String request = readBody(exchange.getRequestBody());
            WebGameSession session;
            if ("/api/start".equals(path)) {
                session = getOrCreateSession(exchange);
                session.start(stringField(request, "name", "Aventurier"), integerField(request, "difficulty", 1));
            } else {
                session = findSession(exchange);
                if (session == null) {
                    send(exchange, 400, "application/json; charset=utf-8",
                            "{\"error\":\"Votre session a expiré. Lancez une nouvelle partie.\"}", "no-store");
                    return;
                }
                if ("/api/play".equals(path)) {
                    session.playCard(integerField(request, "card", -1), integerField(request, "target", -1));
                } else if ("/api/end-turn".equals(path)) {
                    session.endTurn();
                } else if ("/api/reward".equals(path)) {
                    session.chooseReward(integerField(request, "index", -1));
                } else if ("/api/rest".equals(path)) {
                    session.chooseRest(integerField(request, "choice", -1), integerField(request, "index", -1));
                } else if ("/api/event".equals(path)) {
                    session.chooseEvent(integerField(request, "choice", -1));
                } else if ("/api/continue".equals(path)) {
                    session.continueEvent();
                } else {
                    send(exchange, 404, "application/json; charset=utf-8", "{\"error\":\"Action inconnue.\"}", "no-store");
                    return;
                }
            }
            send(exchange, 200, "application/json; charset=utf-8", session.stateJson(), "no-store");
        } catch (IllegalArgumentException exception) {
            send(exchange, 400, "application/json; charset=utf-8",
                    "{\"error\":\"" + escapeJson(exception.getMessage()) + "\"}", "no-store");
        } catch (RuntimeException exception) {
            System.err.println("Erreur API : " + exception.getMessage());
            exception.printStackTrace(System.err);
            send(exchange, 500, "application/json; charset=utf-8",
                    "{\"error\":\"Une erreur interne est survenue.\"}", "no-store");
        }
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            send(exchange, 405, "text/plain; charset=utf-8", "Méthode non autorisée.", "no-store");
            return;
        }
        String path = exchange.getRequestURI().getPath();
        if ("/favicon.ico".equals(path)) {
            sendNoContent(exchange);
            return;
        }
        if (path.startsWith("/assets/")) {
            serveAsset(exchange, path.substring("/assets/".length()));
            return;
        }
        String fileName;
        String contentType;
        if ("/".equals(path) || "/index.html".equals(path)) {
            fileName = "index.html";
            contentType = "text/html; charset=utf-8";
        } else if ("/styles.css".equals(path)) {
            fileName = "styles.css";
            contentType = "text/css; charset=utf-8";
        } else if ("/app.js".equals(path)) {
            fileName = "app.js";
            contentType = "text/javascript; charset=utf-8";
        } else {
            send(exchange, 404, "text/plain; charset=utf-8", "Ressource introuvable.", "no-store");
            return;
        }

        try (InputStream resource = WebServer.class.getResourceAsStream("/web/" + fileName)) {
            if (resource != null) {
                send(exchange, 200, contentType, new String(resource.readAllBytes(), StandardCharsets.UTF_8), "no-cache");
                return;
            }
        }
        Path file = Path.of("web", fileName);
        if (!Files.isRegularFile(file)) {
            send(exchange, 404, "text/plain; charset=utf-8", "Ressource introuvable.", "no-store");
            return;
        }
        send(exchange, 200, contentType, Files.readString(file, StandardCharsets.UTF_8), "no-cache");
    }

    private void serveAsset(HttpExchange exchange, String assetName) throws IOException {
        if (!ASSET_NAME_PATTERN.matcher(assetName).matches()) {
            send(exchange, 404, "text/plain; charset=utf-8", "Ressource introuvable.", "no-store");
            return;
        }
        String contentType = assetContentType(assetName);
        try (InputStream resource = WebServer.class.getResourceAsStream("/web/assets/" + assetName)) {
            if (resource != null) {
                sendBytes(exchange, 200, contentType, resource.readAllBytes(), "public, max-age=86400");
                return;
            }
        }
        Path file = Path.of("web", "assets", assetName);
        if (!Files.isRegularFile(file)) {
            send(exchange, 404, "text/plain; charset=utf-8", "Ressource introuvable.", "no-store");
            return;
        }
        sendBytes(exchange, 200, contentType, Files.readAllBytes(file), "public, max-age=86400");
    }

    private static String assetContentType(String fileName) {
        if (fileName.endsWith(".png")) return "image/png";
        if (fileName.endsWith(".webp")) return "image/webp";
        if (fileName.endsWith(".svg")) return "image/svg+xml";
        return "image/jpeg";
    }

    private WebGameSession findSession(HttpExchange exchange) {
        String sessionId = extractSessionId(exchange);
        if (sessionId == null) {
            return null;
        }
        SessionEntry entry = sessions.get(sessionId);
        if (entry == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        if (now - entry.lastAccessMillis > SESSION_TTL_MILLIS) {
            sessions.remove(sessionId, entry);
            return null;
        }
        entry.touch(now);
        return entry.session;
    }

    private WebGameSession getOrCreateSession(HttpExchange exchange) {
        WebGameSession existing = findSession(exchange);
        if (existing != null) {
            return existing;
        }
        if (sessions.size() >= MAX_SESSIONS) {
            evictExpiredSessions();
            evictOldestIfNeeded();
        }
        String sessionId = generateSessionId();
        SessionEntry entry = new SessionEntry(new WebGameSession(), System.currentTimeMillis());
        sessions.put(sessionId, entry);
        setSessionCookie(exchange, sessionId);
        return entry.session;
    }

    private void evictExpiredSessions() {
        long cutoff = System.currentTimeMillis() - SESSION_TTL_MILLIS;
        sessions.entrySet().removeIf(entry -> entry.getValue().lastAccessMillis < cutoff);
    }

    private void evictOldestIfNeeded() {
        while (sessions.size() >= MAX_SESSIONS) {
            String oldestKey = sessions.entrySet().stream()
                    .min(Comparator.comparingLong(entry -> entry.getValue().lastAccessMillis))
                    .map(Map.Entry::getKey)
                    .orElse(null);
            if (oldestKey == null) {
                break;
            }
            sessions.remove(oldestKey);
        }
    }

    private String generateSessionId() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String extractSessionId(HttpExchange exchange) {
        List<String> cookieHeaders = exchange.getRequestHeaders().get("Cookie");
        if (cookieHeaders == null) {
            return null;
        }
        for (String header : cookieHeaders) {
            String[] parts = header.split(";");
            for (String part : parts) {
                String trimmed = part.trim();
                int separator = trimmed.indexOf('=');
                if (separator <= 0) {
                    continue;
                }
                String name = trimmed.substring(0, separator).trim();
                if (!SESSION_COOKIE.equals(name)) {
                    continue;
                }
                String value = trimmed.substring(separator + 1).trim();
                if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                    value = value.substring(1, value.length() - 1);
                }
                if (SESSION_ID_PATTERN.matcher(value).matches()) {
                    return value;
                }
            }
        }
        return null;
    }

    private static void setSessionCookie(HttpExchange exchange, String sessionId) {
        StringBuilder cookie = new StringBuilder();
        cookie.append(SESSION_COOKIE).append('=').append(sessionId)
                .append("; Path=/; HttpOnly; SameSite=Lax; Max-Age=")
                .append(TimeUnit.MILLISECONDS.toSeconds(SESSION_TTL_MILLIS));
        String forwardedProto = exchange.getRequestHeaders().getFirst("X-Forwarded-Proto");
        if (forwardedProto != null && "https".equalsIgnoreCase(forwardedProto.split(",")[0].trim())) {
            cookie.append("; Secure");
        }
        exchange.getResponseHeaders().add("Set-Cookie", cookie.toString());
    }

    private static String readBody(InputStream input) throws IOException {
        byte[] bytes = input.readNBytes(MAX_REQUEST_BYTES + 1);
        if (bytes.length > MAX_REQUEST_BYTES) {
            throw new IllegalArgumentException("La requête est trop volumineuse.");
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static int integerField(String json, String key, int fallback) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+)").matcher(json);
        if (!matcher.find()) return fallback;
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Valeur numérique invalide pour " + key + ".");
        }
    }

    private static String stringField(String json, String key, String fallback) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").matcher(json);
        if (!matcher.find()) return fallback;
        return unescapeJson(matcher.group(1)).trim();
    }

    private static String unescapeJson(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (current != '\\' || i + 1 >= value.length()) {
                result.append(current);
                continue;
            }
            char next = value.charAt(++i);
            switch (next) {
                case '"': result.append('"'); break;
                case '\\': result.append('\\'); break;
                case '/': result.append('/'); break;
                case 'b': result.append('\b'); break;
                case 'f': result.append('\f'); break;
                case 'n': result.append('\n'); break;
                case 'r': result.append('\r'); break;
                case 't': result.append('\t'); break;
                case 'u':
                    if (i + 4 < value.length()) {
                        String hex = value.substring(i + 1, i + 5);
                        try {
                            result.append((char) Integer.parseInt(hex, 16));
                            i += 4;
                        } catch (NumberFormatException ignored) {
                            result.append("\\u");
                        }
                    } else {
                        result.append("\\u");
                    }
                    break;
                default:
                    result.append(next);
                    break;
            }
        }
        return result.toString();
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static void sendNoContent(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Referrer-Policy", "same-origin");
        exchange.sendResponseHeaders(204, -1);
        exchange.close();
    }

    private static void send(HttpExchange exchange, int status, String contentType, String body, String cacheControl)
            throws IOException {
        sendBytes(exchange, status, contentType, body.getBytes(StandardCharsets.UTF_8), cacheControl);
    }

    private static void sendBytes(HttpExchange exchange, int status, String contentType, byte[] bytes, String cacheControl)
            throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Referrer-Policy", "same-origin");
        exchange.getResponseHeaders().set("Cache-Control", cacheControl);
        if ("HEAD".equals(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Content-Length", String.valueOf(bytes.length));
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(status, bytes.length);
        try {
            exchange.getResponseBody().write(bytes);
        } finally {
            exchange.close();
        }
    }

    private static final class SessionEntry {
        private final WebGameSession session;
        private volatile long lastAccessMillis;

        private SessionEntry(WebGameSession session, long now) {
            this.session = session;
            this.lastAccessMillis = now;
        }

        private void touch(long now) {
            this.lastAccessMillis = now;
        }
    }
}
