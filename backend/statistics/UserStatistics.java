package statistics;

import database.MusicDatabase;
import database.MusicDatabase.TopPeriod;
import models.Artist;
import models.Song;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.Optional;

public class UserStatistics {
    private final String userId;
    private final MusicDatabase database;
    private ListeningHistoryStatistics history;
    private TopTracksStatistics topTracks;
    private TopArtistsStatistics topArtists;

    public UserStatistics(String userId, MusicDatabase database) throws SQLException {
        this.userId = userId;
        this.database = database;
        refreshAll();
    }

    public final void refreshAll() throws SQLException {
        var newHistory = new ListeningHistoryStatistics(database.getListeningHistory(userId));
        var newTopTracks = new TopTracksStatistics(
                database.getTopTracks(userId, TopPeriod.SHORT_TERM),
                database.getTopTracks(userId, TopPeriod.MEDIUM_TERM),
                database.getTopTracks(userId, TopPeriod.LONG_TERM));
        var newTopArtists = new TopArtistsStatistics(
                database.getTopArtists(userId, TopPeriod.SHORT_TERM),
                database.getTopArtists(userId, TopPeriod.MEDIUM_TERM),
                database.getTopArtists(userId, TopPeriod.LONG_TERM));

        history = newHistory;
        topTracks = newTopTracks;
        topArtists = newTopArtists;
    }

    public MusicStatistics getMusicStatistics() {
        return MusicStatistics.calculate(history.songsByPlayedAt(), topTracks);
    }

    public Optional<String> closestTaylorSwiftEra() {
        return history.closestTaylorSwiftEra();
    }

    // Consultas directas de los tops cargados por refreshAll(), identificados por su posición en el mapa.
    public HashMap<Integer, Song> getTopTracksShort() {
        return topTracks.shortTerm();
    }

    public HashMap<Integer, Song> getTopTracksMedium() {
        return topTracks.mediumTerm();
    }

    public HashMap<Integer, Song> getTopTracksLong() {
        return topTracks.longTerm();
    }

    public HashMap<Integer, Artist> getTopArtistsShort() {
        return topArtists.shortTerm();
    }

    public HashMap<Integer, Artist> getTopArtistsMedium() {
        return topArtists.mediumTerm();
    }

    public HashMap<Integer, Artist> getTopArtistsLong() {
        return topArtists.longTerm();
    }

    public ListeningHistoryStatistics getHistory() {
        return history;
    }

    public TopTracksStatistics getTopTracks() {
        return topTracks;
    }

    public TopArtistsStatistics getTopArtists() {
        return topArtists;
    }
}
