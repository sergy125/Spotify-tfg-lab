package statistics;

import models.Song;
import java.util.*;
import java.util.function.Function;

/** Las medias cuentan escuchas; las listas de extremos muestran canciones distintas. */
public record SongStatistics(int samples, int uniqueSongs, Map<String, Double> soundProfile,
        Double averageBpm, List<Song> slowest, List<Song> fastest,
        Song saddest, Song happiest, Double averageDurationMs,
        List<Song> shortest, List<Song> longest, String genreStatus) {

    public static SongStatistics calculate(Collection<Song> songs) {
        Map<String, Double> profile = new LinkedHashMap<>();
        profile.put("energy", average(songs, Song::getEnergy, true));
        profile.put("danceability", average(songs, Song::getDanceability, true));
        profile.put("valence", average(songs, Song::getValence, true));
        profile.put("acousticness", average(songs, Song::getAcousticness, true));
        profile.put("instrumentalness", average(songs, Song::getInstrumentalness, true));
        List<Song> tempo = sorted(songs, Song::getTempo, false);
        List<Song> duration = sorted(songs, s -> number(s.getDuracionMs()), false);
        List<Song> mood = sorted(songs, Song::getValence, true);
        return new SongStatistics(songs.size(), distinct(songs).size(), profile,
                average(songs, Song::getTempo, false), first(tempo), last(tempo),
                mood.isEmpty() ? null : mood.getFirst(), mood.isEmpty() ? null : mood.getLast(),
                average(songs, s -> number(s.getDuracionMs()), false), first(duration), last(duration),
                "unavailable: genres are not stored");
    }

    public static List<Song> distinct(Collection<Song> songs) {
        Map<String, Song> result = new TreeMap<>();
        for (Song song : songs) result.putIfAbsent(song.getId(), song);
        return new ArrayList<>(result.values());
    }

    private static Double number(Integer value) { return value == null ? null : value.doubleValue(); }

    private static boolean valid(Double value, boolean normalized) {
        return value != null && Double.isFinite(value)
                && (normalized ? value >= 0 && value <= 1 : value > 0);
    }

    private static Double average(Collection<Song> songs, Function<Song, Double> field, boolean normalized) {
        double sum = 0;
        int count = 0;
        for (Song song : songs) {
            Double value = field.apply(song);
            if (valid(value, normalized)) { sum += value; count++; }
        }
        return count == 0 ? null : sum / count;
    }

    private static List<Song> sorted(Collection<Song> songs, Function<Song, Double> field, boolean normalized) {
        return distinct(songs).stream().filter(s -> valid(field.apply(s), normalized))
                .sorted(Comparator.comparing(field).thenComparing(Song::getId)).toList();
    }

    private static List<Song> first(List<Song> songs) { return songs.stream().limit(3).toList(); }
    private static List<Song> last(List<Song> songs) { return songs.reversed().stream().limit(3).toList(); }
}
