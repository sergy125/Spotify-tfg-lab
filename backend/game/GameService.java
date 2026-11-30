package game;

import database.MusicDatabase;
import models.Song;
import java.io.IOException;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Una partida en memoria por usuario autenticado; caduca a los treinta minutos. */
public class GameService {
    private final MusicDatabase database;
    private final DeezerClient deezer;
    private final Map<String, GameSession> games = new ConcurrentHashMap<>();

    public GameService(MusicDatabase database) {
        this(database, new DeezerClient());
    }

    public GameService(MusicDatabase database, DeezerClient deezer) {
        this.database = database;
        this.deezer = deezer;
    }

    public List<String> artists(String userId) throws SQLException {
        return ArtistGame.recentArtists(database.getListeningHistory(userId));
    }

    public Map<String, Object> startHistory(String userId) throws SQLException, InterruptedException {
        Collection<Song> songs = database.getListeningHistory(userId).values();
        String source = "history";
        if (songs.isEmpty()) {
            songs = database.getTopTracks(userId, MusicDatabase.TopPeriod.SHORT_TERM).values();
            source = "topShort";
        }
        Map<String, Object> result = save(userId, songs);
        result.put("source", source);
        return result;
    }

    public Map<String, Object> startArtist(String userId, String artist)
            throws SQLException, IOException, InterruptedException {
        if (!artists(userId).contains(artist)) throw new GameException(400, "Elige uno de tus artistas recientes.");
        return save(userId, deezer.findArtistSongs(artist));
    }

    private Map<String, Object> save(String userId, Collection<Song> songs) throws InterruptedException {
        games.entrySet().removeIf(entry -> expired(entry.getValue()));
        GameSession game = GameSession.prepare(songs, deezer, new Random());
        games.put(userId, game);
        return game.state();
    }

    public Map<String, Object> current(String userId) {
        GameSession game = find(userId, null);
        synchronized (game) { return game.state(); }
    }

    public Map<String, Object> startRound(String userId, String gameId, int round) {
        GameSession game = find(userId, gameId);
        synchronized (game) { return game.startRound(round); }
    }

    public Map<String, Object> answer(String userId, String gameId, int round, int option) {
        GameSession game = find(userId, gameId);
        synchronized (game) { return game.submit(round, option); }
    }

    public void cancel(String userId) { games.remove(userId); }

    private GameSession find(String userId, String id) {
        GameSession game = games.get(userId);
        if (game == null || expired(game)) {
            if (game != null) games.remove(userId, game);
            throw new GameException(404, "No hay una partida activa. Empieza otra partida.");
        }
        if (id != null && !game.id.equals(id)) throw new GameException(409, "Esta partida ha sido reemplazada. Recupera la partida actual.");
        return game;
    }

    private boolean expired(GameSession game) { return !Instant.now().isBefore(game.expiresAt); }
}
