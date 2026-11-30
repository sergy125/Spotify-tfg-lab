package statistics;

import models.Song;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;

/** Resultado automático y ambas fuentes para poder compararlas en la app de pruebas. */
public record MusicStatistics(String selectedSource, String selectionReason,
        SongStatistics selected, SongStatistics history, SongStatistics tops,
        int recentValidPlays, int recentUniqueSongs) {
    public static MusicStatistics calculate(Map<String, Song> history, TopTracksStatistics tops) {
        return calculate(history, tops, Instant.now());
    }

    public static MusicStatistics calculate(Map<String, Song> history, TopTracksStatistics tops, Instant now) {
        List<Song> topSongs = new ArrayList<>();
        topSongs.addAll(tops.shortTerm().values());
        topSongs.addAll(tops.mediumTerm().values());
        topSongs.addAll(tops.longTerm().values());
        SongStatistics topStats = SongStatistics.calculate(SongStatistics.distinct(topSongs));
        SongStatistics historyStats = SongStatistics.calculate(history.values());
        List<Song> recent = new ArrayList<>();
        history.forEach((date, song) -> {
            try {
                Instant played = Instant.parse(date);
                if (!played.isBefore(now.minus(Duration.ofDays(30))) && !played.isAfter(now)
                        && complete(song)) recent.add(song);
            } catch (DateTimeParseException ignored) { /* Una fecha inválida no acredita historial reciente. */ }
        });
        int unique = SongStatistics.distinct(recent).size();
        boolean enough = recent.size() >= 20 && unique >= 5;
        return new MusicStatistics(enough ? "history" : "tops",
                enough ? "At least 20 valid plays and 5 distinct songs in the last 30 days"
                        : "History needs 20 valid plays and 5 distinct songs in the last 30 days",
                enough ? historyStats : topStats, historyStats, topStats, recent.size(), unique);
    }

    private static boolean complete(Song s) {
        for (Double value : Arrays.asList(s.getEnergy(), s.getDanceability(), s.getValence(),
                s.getAcousticness(), s.getInstrumentalness())) {
            if (value == null || !Double.isFinite(value) || value < 0 || value > 1) return false;
        }
        return s.getTempo() != null && Double.isFinite(s.getTempo()) && s.getTempo() > 0
                && s.getDuracionMs() != null && s.getDuracionMs() > 0;
    }
}
