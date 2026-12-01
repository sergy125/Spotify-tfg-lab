package database;

import models.Artist;
import models.Event;
import models.Song;
import models.User;

import java.nio.file.Path;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;

/** SQLite access. Requires the org.xerial SQLite JDBC driver at runtime. */
public class MusicDatabase {
    private final String url;

    /** Supports running from either the repository root or backend. */
    public MusicDatabase() {
        this(Path.of(System.getenv().getOrDefault("DB_PATH",
                Files.isDirectory(Path.of("backend", "database")) ? "backend/database/lab" : "database/lab")));
    }

    public MusicDatabase(Path databasePath) {
        url = "jdbc:sqlite:" + databasePath.toAbsolutePath();
    }

    private Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
        } catch (SQLException exception) {
            connection.close();
            throw exception;
        }
        return connection;
    }

    public void deleteAllTables() throws SQLException {
        execute("DROP TABLE IF EXISTS artist_top_short");
        execute("DROP TABLE IF EXISTS artist_top_medium");
        execute("DROP TABLE IF EXISTS artist_top_long");
        execute("DROP TABLE IF EXISTS Historial");
        execute("DROP TABLE IF EXISTS top_short");
        execute("DROP TABLE IF EXISTS top_medium");
        execute("DROP TABLE IF EXISTS top_long");
        execute("DROP TABLE IF EXISTS Songs");
        deleteUsersTable();
    }

    public void createAllTables() throws SQLException {
        createUsersTable();
        execute("""
                CREATE TABLE IF NOT EXISTS sessions (
                    token_hash TEXT NOT NULL PRIMARY KEY,
                    user_id TEXT NOT NULL REFERENCES Users(user_id) ON DELETE CASCADE,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL
                )
                """);
        createSongsTable();
        createHistorialTable();
        createTopShortTable();
        createTopMediumTable();
        createTopLongTable();
        createArtistTopShortTable();
        createArtistTopMediumTable();
        createArtistTopLongTable();
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    public void createUsersTable() throws SQLException {
        execute("CREATE TABLE IF NOT EXISTS Users (user_id TEXT PRIMARY KEY NOT NULL, access_token TEXT, refresh_token TEXT, expires_at TEXT, authorized_at TEXT)");
    }

    public void deleteUsersTable() throws SQLException {
        execute("DROP TABLE IF EXISTS sessions");
        execute("DROP TABLE IF EXISTS Users");
    }

    public void saveSession(String tokenHash, String userId, long createdAt, long expiresAt) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO sessions (token_hash, user_id, created_at, expires_at) VALUES (?, ?, ?, ?)")) {
            statement.setString(1, tokenHash);
            statement.setString(2, userId);
            statement.setLong(3, createdAt);
            statement.setLong(4, expiresAt);
            statement.executeUpdate();
        }
    }

    public Optional<String> findSessionUser(String tokenHash, long now) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT user_id FROM sessions WHERE token_hash = ? AND expires_at > ?")) {
            statement.setString(1, tokenHash);
            statement.setLong(2, now);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? Optional.of(result.getString("user_id")) : Optional.empty();
            }
        }
    }

    public void createUser(User user) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO Users (user_id, access_token, refresh_token, expires_at, authorized_at) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, user.getUserId());
            statement.setString(2, user.getAccessToken());
            statement.setString(3, user.getRefreshToken());
            statement.setString(4, user.getExpiresAt());
            statement.setString(5, user.getAuthorizedAt());
            statement.executeUpdate();
        }
    }

    public List<String> listUsers() throws SQLException {
        List<String> users = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("SELECT user_id FROM Users ORDER BY user_id");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) users.add(result.getString("user_id"));
        }
        return users;
    }

    public Optional<User> getUser(String userId) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("SELECT * FROM Users WHERE user_id = ?")) {
            statement.setString(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return Optional.empty();
                return Optional.of(new User(result.getString("user_id"), result.getString("access_token"),
                        result.getString("refresh_token"), result.getString("expires_at"),
                        result.getString("authorized_at")));
            }
        }
    }

    public boolean updateUser(User user) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE Users SET access_token = ?, refresh_token = ?, expires_at = ?, authorized_at = ? WHERE user_id = ?")) {
            statement.setString(1, user.getAccessToken());
            statement.setString(2, user.getRefreshToken());
            statement.setString(3, user.getExpiresAt());
            statement.setString(4, user.getAuthorizedAt());
            statement.setString(5, user.getUserId());
            return statement.executeUpdate() > 0;
        }
    }

    public boolean deleteUser(String userId) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM Users WHERE user_id = ?")) {
            statement.setString(1, userId);
            return statement.executeUpdate() > 0;
        }
    }

    public void createSongsTable() throws SQLException {
        execute("CREATE TABLE IF NOT EXISTS Songs (\"id\" TEXT PRIMARY KEY NOT NULL, \"nombre\" TEXT, \"artistas\" TEXT, \"album\" TEXT, \"duracionMs\" INTEGER, \"popularidad\" INTEGER, \"href\" TEXT, \"isrc\" TEXT, \"acousticness\" REAL, \"danceability\" REAL, \"energy\" REAL, \"instrumentalness\" REAL, \"key\" INTEGER, \"liveness\" REAL, \"loudness\" REAL, \"mode\" INTEGER, \"speechiness\" REAL, \"tempo\" REAL, \"valence\" REAL)");
        addColumnIfMissing("Songs", "ai", "BOOLEAN NOT NULL DEFAULT 0 CHECK (ai IN (0, 1))");
        addColumnIfMissing("Songs", "image_url", "TEXT");
    }

    private void addColumnIfMissing(String table, String column, String definition) throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            try (ResultSet columns = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
                while (columns.next()) {
                    if (column.equals(columns.getString("name"))) return;
                }
            }
            statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    public void createHistorialTable() throws SQLException {
        execute("CREATE TABLE IF NOT EXISTS Historial (user_id TEXT NOT NULL, song_id TEXT NOT NULL REFERENCES Songs(id), played_at TEXT NOT NULL, PRIMARY KEY (user_id, song_id, played_at))");
    }

    public void createTopShortTable() throws SQLException {
        execute("CREATE TABLE IF NOT EXISTS top_short (user_id TEXT NOT NULL, position INTEGER NOT NULL CHECK (position > 0), song_id TEXT NOT NULL REFERENCES Songs(id), PRIMARY KEY (user_id, position))");
    }

    public void createTopMediumTable() throws SQLException {
        execute("CREATE TABLE IF NOT EXISTS top_medium (user_id TEXT NOT NULL, position INTEGER NOT NULL CHECK (position > 0), song_id TEXT NOT NULL REFERENCES Songs(id), PRIMARY KEY (user_id, position))");
    }

    public void createTopLongTable() throws SQLException {
        execute("CREATE TABLE IF NOT EXISTS top_long (user_id TEXT NOT NULL, position INTEGER NOT NULL CHECK (position > 0), song_id TEXT NOT NULL REFERENCES Songs(id), PRIMARY KEY (user_id, position))");
    }

    public void createArtistTopShortTable() throws SQLException {
        createArtistTopTable("artist_top_short");
    }

    public void createArtistTopMediumTable() throws SQLException {
        createArtistTopTable("artist_top_medium");
    }

    public void createArtistTopLongTable() throws SQLException {
        createArtistTopTable("artist_top_long");
    }

    private void createArtistTopTable(String table) throws SQLException {
        execute("CREATE TABLE IF NOT EXISTS " + table + " (user_id TEXT NOT NULL, "
                + "position INTEGER NOT NULL CHECK (position > 0), artist_id TEXT NOT NULL, "
                + "nombre TEXT NOT NULL, href TEXT, PRIMARY KEY (user_id, position), UNIQUE (user_id, artist_id))");
        addColumnIfMissing(table, "image_url", "TEXT");
    }

    public void replaceArtistTopShort(String userId, List<Artist> artists) throws SQLException {
        replaceArtistTop("artist_top_short", userId, artists);
    }

    public void replaceArtistTopMedium(String userId, List<Artist> artists) throws SQLException {
        replaceArtistTop("artist_top_medium", userId, artists);
    }

    public void replaceArtistTopLong(String userId, List<Artist> artists) throws SQLException {
        replaceArtistTop("artist_top_long", userId, artists);
    }

    // Nombres de tabla internos. Se sustituye solo el top del usuario en una transacción.
    private void replaceArtistTop(String table, String userId, List<Artist> artists) throws SQLException {
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try (PreparedStatement delete = connection.prepareStatement("DELETE FROM " + table + " WHERE user_id = ?");
                 PreparedStatement insert = connection.prepareStatement("INSERT INTO " + table
                         + " (user_id, position, artist_id, nombre, href, image_url) VALUES (?, ?, ?, ?, ?, ?)")) {
                delete.setString(1, userId);
                delete.executeUpdate();
                for (int i = 0; i < artists.size(); i++) {
                    Artist artist = artists.get(i);
                    insert.setString(1, userId);
                    insert.setInt(2, i + 1);
                    insert.setString(3, artist.id());
                    insert.setString(4, artist.nombre());
                    insert.setString(5, artist.href());
                    insert.setString(6, artist.imageUrl());
                    insert.addBatch();
                }
                insert.executeBatch();
                connection.commit();
            } catch (SQLException | RuntimeException ex) {
                connection.rollback();
                throw ex;
            }
        }
    }

    public void createSong(Song song) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("INSERT INTO Songs (\"id\", \"nombre\", \"artistas\", \"album\", \"duracionMs\", \"popularidad\", \"href\", \"isrc\", \"acousticness\", \"danceability\", \"energy\", \"instrumentalness\", \"key\", \"liveness\", \"loudness\", \"mode\", \"speechiness\", \"tempo\", \"valence\", ai, image_url) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            statement.setObject(1, song.getId());
            statement.setObject(2, song.getNombre());
            statement.setObject(3, song.getArtistas());
            statement.setObject(4, song.getAlbum());
            statement.setObject(5, song.getDuracionMs());
            statement.setObject(6, song.getPopularidad());
            statement.setObject(7, song.getHref());
            statement.setObject(8, song.getIsrc());
            statement.setObject(9, song.getAcousticness());
            statement.setObject(10, song.getDanceability());
            statement.setObject(11, song.getEnergy());
            statement.setObject(12, song.getInstrumentalness());
            statement.setObject(13, song.getKey());
            statement.setObject(14, song.getLiveness());
            statement.setObject(15, song.getLoudness());
            statement.setObject(16, song.getMode());
            statement.setObject(17, song.getSpeechiness());
            statement.setObject(18, song.getTempo());
            statement.setObject(19, song.getValence());
            statement.setBoolean(20, song.isAi());
            statement.setString(21, song.getImageUrl());
            statement.executeUpdate();
        }
    }

    public List<String> listAiSongIds() throws SQLException {
        List<String> ids = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("SELECT id FROM Songs WHERE ai = 1 ORDER BY id");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) ids.add(result.getString("id"));
        }
        return ids;
    }

    public Optional<Song> getSong(String songId) throws SQLException {
        try (Connection connection = connect()) {
            return findSong(connection, songId);
        }
    }

    private Optional<Song> findSong(Connection connection, String songId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM Songs WHERE id = ?")) {
            statement.setString(1, songId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return Optional.empty();
                return Optional.of(readSong(result));
            }
        }
    }

    private Song readSong(ResultSet result) throws SQLException {
        Song song = new Song();
        song.setId(result.getString("id"));
        song.setAi(result.getBoolean("ai"));
        song.setImageUrl(result.getString("image_url"));
        song.setNombre(result.getString("nombre"));
        song.setArtistas(result.getString("artistas"));
        song.setAlbum(result.getString("album"));
        song.setDuracionMs(result.getObject("duracionMs") == null ? null : result.getInt("duracionMs"));
        song.setPopularidad(result.getObject("popularidad") == null ? null : result.getInt("popularidad"));
        song.setHref(result.getString("href"));
        song.setIsrc(result.getString("isrc"));
        song.setAcousticness(result.getObject("acousticness") == null ? null : result.getDouble("acousticness"));
        song.setDanceability(result.getObject("danceability") == null ? null : result.getDouble("danceability"));
        song.setEnergy(result.getObject("energy") == null ? null : result.getDouble("energy"));
        song.setInstrumentalness(result.getObject("instrumentalness") == null ? null : result.getDouble("instrumentalness"));
        song.setKey(result.getObject("key") == null ? null : result.getInt("key"));
        song.setLiveness(result.getObject("liveness") == null ? null : result.getDouble("liveness"));
        song.setLoudness(result.getObject("loudness") == null ? null : result.getDouble("loudness"));
        song.setMode(result.getObject("mode") == null ? null : result.getInt("mode"));
        song.setSpeechiness(result.getObject("speechiness") == null ? null : result.getDouble("speechiness"));
        song.setTempo(result.getObject("tempo") == null ? null : result.getDouble("tempo"));
        song.setValence(result.getObject("valence") == null ? null : result.getDouble("valence"));
        return song;
    }

    public enum TopPeriod {
        SHORT_TERM("short"), MEDIUM_TERM("medium"), LONG_TERM("long");

        private final String suffix;

        TopPeriod(String suffix) {
            this.suffix = suffix;
        }
    }

    public HashMap<String, Song> getListeningHistory(String userId) throws SQLException {
        HashMap<String, Song> history = new HashMap<>();
        String sql = "SELECT h.played_at, s.* FROM Historial h JOIN Songs s ON s.id = h.song_id "
                + "WHERE h.user_id = ? ORDER BY h.song_id";
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    history.putIfAbsent(result.getString("played_at"), readSong(result));
                }
            }
        }
        return history;
    }

    public HashMap<Integer, Song> getTopTracks(String userId, TopPeriod period) throws SQLException {
        HashMap<Integer, Song> tracks = new HashMap<>();
        String sql = "SELECT t.position, s.* FROM top_" + period.suffix
                + " t JOIN Songs s ON s.id = t.song_id WHERE t.user_id = ?";
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    tracks.put(result.getInt("position"), readSong(result));
                }
            }
        }
        return tracks;
    }

    public HashMap<Integer, Artist> getTopArtists(String userId, TopPeriod period) throws SQLException {
        HashMap<Integer, Artist> artists = new HashMap<>();
        String sql = "SELECT position, artist_id, nombre, href, image_url FROM artist_top_" + period.suffix
                + " WHERE user_id = ?";
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, userId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    artists.put(result.getInt("position"), new Artist(result.getString("artist_id"),
                            result.getString("nombre"), result.getString("href"), result.getString("image_url")));
                }
            }
        }
        return artists;
    }

    public List<String> listSongsWithoutImages() throws SQLException {
        List<String> ids = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id FROM Songs WHERE image_url IS NULL OR image_url = '' ORDER BY id");
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) ids.add(rows.getString("id"));
        }
        return ids;
    }

    public void fillMissingSongImage(String songId, String imageUrl) throws SQLException {
        writeSongImage(songId, imageUrl, " AND (image_url IS NULL OR image_url = '')");
    }

    public void updateSongImage(String songId, String imageUrl) throws SQLException {
        writeSongImage(songId, imageUrl, "");
    }

    private void writeSongImage(String songId, String imageUrl, String condition) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE Songs SET image_url = ? WHERE id = ?" + condition)) {
            statement.setString(1, imageUrl);
            statement.setString(2, songId);
            statement.executeUpdate();
        }
    }

    public boolean updateSong(Song song) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("UPDATE Songs SET \"nombre\" = ?, \"artistas\" = ?, \"album\" = ?, \"duracionMs\" = ?, \"popularidad\" = ?, \"href\" = ?, \"isrc\" = ?, \"acousticness\" = ?, \"danceability\" = ?, \"energy\" = ?, \"instrumentalness\" = ?, \"key\" = ?, \"liveness\" = ?, \"loudness\" = ?, \"mode\" = ?, \"speechiness\" = ?, \"tempo\" = ?, \"valence\" = ?, ai = ? WHERE id = ?")) {
            statement.setObject(1, song.getNombre());
            statement.setObject(2, song.getArtistas());
            statement.setObject(3, song.getAlbum());
            statement.setObject(4, song.getDuracionMs());
            statement.setObject(5, song.getPopularidad());
            statement.setObject(6, song.getHref());
            statement.setObject(7, song.getIsrc());
            statement.setObject(8, song.getAcousticness());
            statement.setObject(9, song.getDanceability());
            statement.setObject(10, song.getEnergy());
            statement.setObject(11, song.getInstrumentalness());
            statement.setObject(12, song.getKey());
            statement.setObject(13, song.getLiveness());
            statement.setObject(14, song.getLoudness());
            statement.setObject(15, song.getMode());
            statement.setObject(16, song.getSpeechiness());
            statement.setObject(17, song.getTempo());
            statement.setObject(18, song.getValence());
            statement.setBoolean(19, song.isAi());
            statement.setObject(20, song.getId());
            return statement.executeUpdate() > 0;
        }
    }

    public boolean deleteSong(String songId) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM Songs WHERE id = ?")) {
            statement.setString(1, songId);
            return statement.executeUpdate() > 0;
        }
    }

    public void createEvent(Event event) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO Historial (user_id, song_id, played_at) VALUES (?, ?, ?)")) {
            bindEvent(statement, event, 1);
            statement.executeUpdate();
        }
    }

    public Optional<Event> getEvent(Event event) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT user_id, song_id, played_at FROM Historial WHERE user_id = ? AND song_id = ? AND played_at = ?")) {
            bindEvent(statement, event, 1);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return Optional.empty();
                Song song = findSong(connection, result.getString("song_id"))
                        .orElseThrow(() -> new SQLException("Song missing for history event"));
                return Optional.of(new Event(new User(result.getString("user_id")), song,
                        result.getString("played_at")));
            }
        }
    }

    /** All three original fields identify the listen being replaced. */
    public boolean updateEvent(Event original, Event updated) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE Historial SET user_id = ?, song_id = ?, played_at = ? WHERE user_id = ? AND song_id = ? AND played_at = ?")) {
            bindEvent(statement, updated, 1);
            bindEvent(statement, original, 4);
            return statement.executeUpdate() > 0;
        }
    }

    public boolean deleteEvent(Event event) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM Historial WHERE user_id = ? AND song_id = ? AND played_at = ?")) {
            bindEvent(statement, event, 1);
            return statement.executeUpdate() > 0;
        }
    }
    //BORRAR POR USUARIO
    public void deleteHistory(String userId) throws SQLException {
        deleteUserList("Historial", userId);
    }

    public void deleteTopShort(String userId) throws SQLException {
        deleteUserList("top_short", userId);
    }

    public void deleteTopMedium(String userId) throws SQLException {
        deleteUserList("top_medium", userId);
    }

    public void deleteTopLong(String userId) throws SQLException {
        deleteUserList("top_long", userId);
    }

    public void createTopShort(String userId, int position, String songId) throws SQLException {
        createTopEntry("top_short", userId, position, songId);
    }

    public void createTopMedium(String userId, int position, String songId) throws SQLException {
        createTopEntry("top_medium", userId, position, songId);
    }

    public void createTopLong(String userId, int position, String songId) throws SQLException {
        createTopEntry("top_long", userId, position, songId);
    }

    // Table names only come from the fixed public methods above.
    private void deleteUserList(String table, String userId) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM " + table + " WHERE user_id = ?")) {
            statement.setString(1, userId);
            statement.executeUpdate();
        }
    }

    private void createTopEntry(String table, String userId, int position, String songId) throws SQLException {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO " + table + " (user_id, position, song_id) VALUES (?, ?, ?)")) {
            statement.setString(1, userId);
            statement.setInt(2, position);
            statement.setString(3, songId);
            statement.executeUpdate();
        }
    }

    private void bindEvent(PreparedStatement statement, Event event, int start) throws SQLException {
        statement.setString(start, event.getListener().getUserId());
        statement.setString(start + 1, event.getSong().getId());
        statement.setString(start + 2, event.getTime());
    }
}
