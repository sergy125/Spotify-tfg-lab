package api;

import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;
import database.MusicDatabase;
import game.*;
import models.Song;
import models.User;
import spotify.SpotifyAuth;
import java.nio.file.Files;
import java.lang.reflect.*;
import java.net.*;
import java.net.http.*;
import java.time.Instant;
import java.util.*;

/** HTTP real contra datos y previews simulados, sin Spotify ni Deezer. */
public class GameApiTest {
    static final Gson gson = new Gson();
    static URI base;
    static HttpClient http = HttpClient.newHttpClient();
    static class Reply {
        int code; JsonObject json;
        Reply(int code, String body) { this.code = code; this.json = JsonParser.parseString(body).getAsJsonObject(); }
    }
    static Reply call(String path, String method, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(base.resolve(path));
        if (token != null) request.header("Authorization", "Bearer " + token);
        request.method(method, HttpRequest.BodyPublishers.noBody());
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        var path = Files.createTempFile("spotify-game-api-", ".sqlite");
        MusicDatabase database = new MusicDatabase(path) {
            @Override public HashMap<String, Song> getListeningHistory(String user) {
                HashMap<String, Song> songs = new HashMap<>();
                if (user.equals("top-user") || user.equals("empty")) return songs;
                for (int i = 1; i <= 6; i++) songs.put("2026-11-16T10:00:0" + i + "Z", song(i));
                return songs;
            }
            @Override public HashMap<Integer, Song> getTopTracks(String user, TopPeriod period) {
                assert user.equals("top-user") || user.equals("empty");
                HashMap<Integer, Song> songs = new HashMap<>();
                if (user.equals("top-user")) for (int i = 1; i <= 6; i++) songs.put(i, song(i));
                return songs;
            }
        };
        DeezerClient deezer = new DeezerClient() {
            @Override public Optional<Preview> findPreview(Song song) {
                return Optional.of(new Preview(URI.create("https://test.dzcdn.net/" + song.getId()),
                        "https://www.deezer.com/track/1", "https://images.example/cover.jpg"));
            }
            @Override public List<Song> findArtistSongs(String artist) { return List.of(song(1), song(2), song(3), song(4), song(5)); }
        };
        GameService games = new GameService(database, deezer);
        SpotifyAuth spotify = new SpotifyAuth("test-id", "test-secret", "http://127.0.0.1:8888/callback") {
            @Override public User exchangeCode(String code) {
                assert code.equals("test-code");
                return new User("one");
            }
        };
        ApiModule api = new ApiModule(database, games, spotify);
        database.createAllTables();
        long now = Instant.now().getEpochSecond();
        for (String user : List.of("one", "two", "top-user", "empty")) {
            database.createUser(new User(user));
            database.saveSession(ApiModule.hashToken(user), user, now, now + 600);
        }
        database.saveSession(ApiModule.hashToken("expired"), "one", now - 60, now);
        assert new MusicDatabase(path).findSessionUser(ApiModule.hashToken("one"), now).orElseThrow().equals("one");
        Method handle = ApiModule.class.getDeclaredMethod("handle", com.sun.net.httpserver.HttpExchange.class);
        handle.setAccessible(true);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", request -> {
            try { handle.invoke(api, request); }
            catch (ReflectiveOperationException ex) { throw new RuntimeException(ex); }
        });
        server.start();
        base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        try {
            assert call("/games/history", "POST", null).code == 401;
            assert call("/session", "GET", "expired").code == 401;
            assert call("/session", "GET", "one").json.get("userId").getAsString().equals("one");
            Reply login = call("/auth/login", "POST", null);
            assert login.code == 200;
            String resultPath = "/auth/result?loginId=" + login.json.get("loginId").getAsString();
            assert call(resultPath, "GET", null).json.get("status").getAsString().equals("pending");
            URI authorization = URI.create(login.json.get("authorizationUrl").getAsString());
            String state = Arrays.stream(authorization.getRawQuery().split("&"))
                    .filter(parameter -> parameter.startsWith("state=")).findFirst().orElseThrow();
            String callback = "/callback?code=test-code&" + state;
            assert call(callback, "GET", null).code == 200;
            assert call(callback, "GET", null).code == 400;
            Reply connected = call(resultPath, "GET", null);
            assert connected.json.get("status").getAsString().equals("connected");
            String token = connected.json.get("token").getAsString();
            MusicDatabase reopened = new MusicDatabase(path);
            assert reopened.findSessionUser(ApiModule.hashToken(token), now).orElseThrow().equals("one");
            assert reopened.findSessionUser(token, now).isEmpty();
            assert call("/session", "GET", token).json.get("userId").getAsString().equals("one");
            Reply created = call("/games/history", "POST", "one"); assert created.code == 200 : created.json;
            String id = created.json.get("gameId").getAsString();
            JsonObject round = created.json.getAsJsonObject("round");
            assert round.getAsJsonArray("options").size() == 3;
            assert round.get("imageUrl").getAsString().endsWith("cover.jpg");
            assert !created.json.toString().contains("correct") && !created.json.toString().contains("deezerUrl");
            assert call("/games/current", "GET", "two").code == 404;
            assert call("/games/answer?gameId=" + id + "&round=1&option=1", "POST", "two").code == 404;
            assert call("/games/answer?gameId=" + id + "&round=1&option=1", "POST", "one").code == 409;
            assert call("/games/round/start?gameId=" + id + "&round=1", "POST", "one").code == 200;
            Field gamesField = GameService.class.getDeclaredField("games"); gamesField.setAccessible(true);
            GameSession game = ((Map<String, GameSession>) gamesField.get(games)).get("one");
            Field deadlineField = GameSession.class.getDeclaredField("deadline"); deadlineField.setAccessible(true);
            Object deadline = deadlineField.get(game);
            call("/games/round/start?gameId=" + id + "&round=1", "POST", "one");
            assert deadline.equals(deadlineField.get(game)) : "Replay must not reset time";
            assert call("/games/answer?gameId=" + id + "&round=1&option=0", "POST", "one").code == 409;
            assert call("/games/answer?gameId=" + id + "&round=1&option=4", "POST", "one").code == 400;
            int correct = game.current().options.indexOf(game.current().correct) + 1;
            Reply first = call("/games/answer?gameId=" + id + "&round=1&option=" + correct, "POST", "one");
            assert first.json.get("score").getAsInt() == 1;
            Reply retry = call("/games/answer?gameId=" + id + "&round=1&option=" + correct, "POST", "one");
            assert retry.json.equals(first.json) && game.answered() == 1;
            for (int n = 2; n <= 5; n++) {
                call("/games/round/start?gameId=" + id + "&round=" + n, "POST", "one");
                deadlineField.set(game, Instant.now().minusSeconds(1));
                int answer = game.current().options.indexOf(game.current().correct) + 1;
                Reply timed = call("/games/answer?gameId=" + id + "&round=" + n + "&option=" + answer, "POST", "one");
                assert timed.json.getAsJsonObject("feedback").get("timedOut").getAsBoolean();
                assert timed.json.get("score").getAsInt() == 1;
            }
            Reply finished = call("/games/current", "GET", "one");
            assert finished.json.get("status").getAsString().equals("finished");
            assert !finished.json.has("round") && finished.json.get("answered").getAsInt() == 5;
            assert call("/games/history", "POST", "empty").code == 422;
            Reply top = call("/games/history", "POST", "top-user");
            assert top.json.get("source").getAsString().equals("topShort");
            assert call("/games/artists", "GET", "one").json.getAsJsonArray("artists").size() == 1;
            assert call("/games/artist?artist=Other", "POST", "one").code == 400;
            assert call("/games/artist?artist=Artist", "POST", "one").code == 200;
            assert call("/games/round/start?gameId=" + id + "&round=1", "POST", "one").code == 409;
            assert call("/games/answer?gameId=x&round=bad&option=1", "POST", "one").code == 400;
            assert call("/games/answer?gameId=x&round=1&round=2&option=1", "POST", "one").code == 400;
            assert call("/games/current", "DELETE", "one").code == 200;
            assert call("/games/current", "GET", "one").code == 404;
            System.out.println("GameApiTest OK: auth, isolation, both games, fallback, 5 rounds, replay, timeout, retry, validation and cancellation");
        } finally {
            server.stop(0);
            Files.deleteIfExists(path);
        }
    }
    static Song song(int i) { return new Song("" + i, "Song " + i, "Artist", "Album", 1000, 10, "", "ISRC" + i); }
}
