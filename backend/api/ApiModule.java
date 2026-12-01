package api;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import database.MusicDatabase;
import game.GameService;
import game.GameException;
import models.User;
import spotify.SpotifyAuth;
import spotify.SpotifyLogin;
import statistics.UserStatistics;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/** API de la app. SyncModule actualiza los datos por separado. */
public class ApiModule {
    private final MusicDatabase database;
    private final GameService games;
    private final SpotifyAuth spotify;
    private final Gson gson = new Gson();
    private final Map<String, PendingLogin> logins = new ConcurrentHashMap<>();
    private HttpServer server;

    public ApiModule(MusicDatabase database) {
        this(database, new GameService(database));
    }

    public ApiModule(MusicDatabase database, SpotifyAuth spotify) {
        this(database, new GameService(database), spotify);
    }

    public ApiModule(MusicDatabase database, GameService games) {
        this(database, games, new SpotifyAuth());
    }

    ApiModule(MusicDatabase database, GameService games, SpotifyAuth spotify) {
        this.database = database;
        this.games = games;
        this.spotify = spotify;
    }

    public synchronized void run() throws IOException, SQLException {
        if (server != null) return;
        database.createAllTables();
        String host = System.getenv().getOrDefault("API_HOST", "127.0.0.1");
        int port = Integer.parseInt(System.getenv().getOrDefault("API_PORT", "8888"));
        HttpServer http = HttpServer.create(new InetSocketAddress(host, port), 0);
        http.createContext("/", this::handle);
        http.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        http.start();
        server = http;
        System.out.println("API iniciada en " + http.getAddress());
        var callback = spotify.getRedirectUri();
        String baseUrl = callback.getScheme() + "://" + callback.getRawAuthority();
        System.out.println("APIBaseURL para Xcode: " + baseUrl);
        System.out.println("Redirect URI para Spotify: " + callback);
        if ("http".equals(callback.getScheme())) {
            System.out.println("La URL es local. Para usar el móvil con datos, configura SPOTIFY_REDIRECT_URI con el túnel HTTPS.");
        }
    }

    private void handle(HttpExchange request) throws IOException {
        try {
            String path = request.getRequestURI().getPath();
            String method = request.getRequestMethod();
            if (path.equals("/auth/login") && method.equals("POST")) {
                startLogin(request);
            } else if (path.equals(spotify.getRedirectUri().getPath()) && method.equals("GET")) {
                finishLogin(request);
            } else if (path.equals("/auth/result") && method.equals("GET")) {
                loginResult(request);
            } else if (path.equals("/session") && method.equals("GET")) {
                String userId = authenticate(request);
                if (userId != null) send(request, 200, Map.of("userId", userId));
            } else if (path.equals("/profile") && method.equals("GET")) {
                String userId = authenticate(request);
                if (userId != null) profile(request, userId);
            } else if (path.equals("/statistics") && method.equals("GET")) {
                String userId = authenticate(request);
                if (userId != null) statistics(request, userId);
            } else if (path.startsWith("/games/")) {
                String userId = authenticate(request);
                if (userId != null) games(request, path, method, userId);
            } else {
                send(request, 404, Map.of("error", "Ruta o método no disponible."));
            }
        } catch (GameException failure) {
            send(request, failure.status, Map.of("error", failure.getMessage()));
        } catch (IllegalArgumentException invalid) {
            send(request, 400, Map.of("error", "Parámetros no válidos."));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            send(request, 503, Map.of("error", "Petición interrumpida. Vuelve a intentarlo."));
        } catch (SQLException | IOException failure) {
            System.getLogger(ApiModule.class.getName()).log(System.Logger.Level.WARNING,
                    "No se pudo completar la consulta de la API", failure);
            send(request, 503, Map.of("error", "Servicio temporalmente no disponible."));
        } finally {
            request.close();
        }
    }

    private void startLogin(HttpExchange request) throws IOException {
        logins.entrySet().removeIf(entry -> entry.getValue().expired());
        String loginId = UUID.randomUUID().toString();
        String state = UUID.randomUUID().toString();
        logins.put(loginId, new PendingLogin(state));
        send(request, 200, Map.of("loginId", loginId,
                "authorizationUrl", spotify.getAuthorizationUri(state).toString()));
    }

    private void finishLogin(HttpExchange request) throws IOException, SQLException, InterruptedException {
        Map<String, String> query = query(request);
        String state = query.getOrDefault("state", "");
        PendingLogin login = logins.values().stream()
                .filter(pending -> pending.state.equals(state)).findFirst().orElse(null);
        if (login == null || login.expired()) {
            send(request, 400, Map.of("error", "Inicio de sesión desconocido o caducado."));
            return;
        }
        // Un mismo callback solo se procesa una vez, aunque llegue concurrentemente.
        synchronized (login) {
            if (login.used) {
                send(request, 400, Map.of("error", "Este enlace ya se ha utilizado."));
                return;
            }
            String code = query.get("code");
            if (query.containsKey("error") || code == null || code.isBlank()) {
                login.used = true;
                login.status = "denied";
                send(request, 400, Map.of("error", "Conexión rechazada. Inicia otra conexión."));
                return;
            }
            login.used = true;
            login.status = "failed";
            User user = spotify.exchangeCode(code);
            // Serializa el alta de una misma cuenta desde dos conexiones a la API.
            synchronized (database) {
                if (database.getUser(user.getUserId()).isPresent()) database.updateUser(user);
                else database.createUser(user);
            }
            String token = UUID.randomUUID().toString();
            long now = Instant.now().getEpochSecond();
            database.saveSession(hashToken(token), user.getUserId(), now, now + 30L * 24 * 3600);
            login.token = token;
            login.status = "connected";
            send(request, 200, Map.of("message", "Spotify conectado. Ya puedes volver a la app."));
        }
    }

    private void loginResult(HttpExchange request) throws IOException {
        PendingLogin login = logins.get(query(request).getOrDefault("loginId", ""));
        if (login == null || login.expired()) {
            send(request, 404, Map.of("error", "Inicio de sesión desconocido o caducado."));
            return;
        }
        synchronized (login) {
            if (login.token == null) send(request, 200, Map.of("status", login.status));
            else send(request, 200, Map.of("status", login.status, "token", login.token));
        }
    }

    private String authenticate(HttpExchange request) throws IOException, SQLException {
        String authorization = request.getRequestHeaders().getFirst("Authorization");
        String userId = null;
        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring(7);
            userId = database.findSessionUser(hashToken(token), Instant.now().getEpochSecond()).orElse(null);
        }
        if (userId == null) send(request, 401, Map.of("error", "Inicia sesión para continuar."));
        return userId;
    }

    static String hashToken(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private void profile(HttpExchange request, String userId)
            throws SQLException, IOException, InterruptedException {
        var user = new SpotifyLogin(spotify, database).getValidUser(userId);
        JsonObject profile = spotify.currentProfile(user.getAccessToken());
        String imageUrl = null;
        if (profile.get("images") instanceof JsonArray images) {
            for (var entry : images) {
                if (entry instanceof JsonObject image && image.get("url") instanceof JsonPrimitive url
                        && url.isString() && url.getAsString().startsWith("https://")) {
                    imageUrl = url.getAsString();
                    break;
                }
            }
        }
        String displayName = profile.get("display_name") instanceof JsonPrimitive name && name.isString()
                ? name.getAsString().strip() : null;
        send(request, 200, new Profile(displayName, imageUrl));
    }

    private record Profile(String displayName, String imageUrl) { }

    private void statistics(HttpExchange request, String userId) throws SQLException, IOException {
        UserStatistics statistics = new UserStatistics(userId, database);
        Map<String, Object> result = new HashMap<>();
        result.put("musicStatistics", statistics.getMusicStatistics());
        result.put("history", statistics.getHistory());
        result.put("topTracks", Map.of("shortTerm", statistics.getTopTracksShort(),
                "mediumTerm", statistics.getTopTracksMedium(), "longTerm", statistics.getTopTracksLong()));
        result.put("topArtists", Map.of("shortTerm", statistics.getTopArtistsShort(),
                "mediumTerm", statistics.getTopArtistsMedium(), "longTerm", statistics.getTopArtistsLong()));
        result.put("closestTaylorSwiftEra", statistics.closestTaylorSwiftEra().orElse(null));
        send(request, 200, result);
    }

    private void games(HttpExchange request, String path, String method, String userId)
            throws IOException, SQLException, InterruptedException {
        Map<String, String> params = query(request);
        if (path.equals("/games/artists") && method.equals("GET")) {
            send(request, 200, Map.of("artists", games.artists(userId)));
        } else if (path.equals("/games/history") && method.equals("POST")) {
            send(request, 200, games.startHistory(userId));
        } else if (path.equals("/games/artist") && method.equals("POST")) {
            send(request, 200, games.startArtist(userId, required(params, "artist")));
        } else if (path.equals("/games/current") && method.equals("GET")) {
            send(request, 200, games.current(userId));
        } else if (path.equals("/games/current") && method.equals("DELETE")) {
            games.cancel(userId);
            send(request, 200, Map.of("status", "cancelled"));
        } else if (path.equals("/games/round/start") && method.equals("POST")) {
            send(request, 200, games.startRound(userId, required(params, "gameId"),
                    Integer.parseInt(required(params, "round"))));
        } else if (path.equals("/games/answer") && method.equals("POST")) {
            send(request, 200, games.answer(userId, required(params, "gameId"),
                    Integer.parseInt(required(params, "round")), Integer.parseInt(required(params, "option"))));
        } else {
            send(request, 404, Map.of("error", "Ruta o método no disponible."));
        }
    }

    private String required(Map<String, String> params, String name) {
        String value = params.get(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException();
        return value;
    }

    private Map<String, String> query(HttpExchange request) {
        Map<String, String> values = new HashMap<>();
        String query = request.getRequestURI().getRawQuery();
        if (query == null) return values;
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            String value = parts.length == 2 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "";
            if (values.putIfAbsent(key, value) != null) throw new IllegalArgumentException();
        }
        return values;
    }

    private void send(HttpExchange request, int status, Object result) throws IOException {
        byte[] body = gson.toJson(result).getBytes(StandardCharsets.UTF_8);
        request.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        request.getResponseHeaders().set("Cache-Control", "no-store");
        request.getResponseHeaders().set("Referrer-Policy", "no-referrer");
        request.sendResponseHeaders(status, body.length);
        request.getResponseBody().write(body);
    }

    private static class PendingLogin {
        final String state;
        final Instant expiresAt = Instant.now().plusSeconds(600);
        boolean used;
        String status = "pending";
        String token;

        PendingLogin(String state) { this.state = state; }
        boolean expired() { return !Instant.now().isBefore(expiresAt); }
    }

}
