package statistics;

import models.Song;
import java.time.Instant;
import java.util.*;

public class MusicStatisticsTest {
    public static void main(String[] args) {
        Song a = song("a", 60, 1000, .1);
        Song b = song("b", 180, 3000, .9);
        var result = SongStatistics.calculate(List.of(a, a, b));
        assert result.averageBpm() == 100;
        assert result.uniqueSongs() == 2;
        assert result.slowest().size() == 2;
        assert result.saddest() == a && result.happiest() == b;
        assert result.shortest().getFirst() == a && result.longest().getFirst() == b;
        assert SongStatistics.calculate(List.of()).averageBpm() == null;
        Song missing = new Song(); missing.setId("missing"); missing.setTempo(Double.NaN);
        assert SongStatistics.calculate(List.of(a, missing)).averageBpm() == 60;
        var top = new HashMap<Integer, Song>(); top.put(1, a); top.put(2, b);
        var tops = new TopTracksStatistics(top, top, top);
        Instant now = Instant.parse("2026-11-16T12:00:00Z");
        var history = new HashMap<String, Song>();
        assert MusicStatistics.calculate(history, tops, now).selectedSource().equals("tops");
        assert MusicStatistics.calculate(history, tops, now).tops().samples() == 2;
        for (int i = 0; i < 20; i++) history.put(now.minusSeconds(i).toString(), song("s" + i % 5, 100, 2000, .5));
        assert MusicStatistics.calculate(history, tops, now).selectedSource().equals("history");
        assert MusicStatistics.calculate(history, tops, now.plusSeconds(31 * 86400L)).selectedSource().equals("tops");
        history.clear();
        for (int i = 0; i < 20; i++) history.put(now.minusSeconds(i).toString(), a);
        assert MusicStatistics.calculate(history, tops, now).selectedSource().equals("tops");
        assert result.averageDurationMs() == 5000.0 / 3;
        System.out.println("MusicStatisticsTest OK");
    }

    private static Song song(String id, double bpm, int duration, double valence) {
        Song s = new Song(); s.setId(id); s.setTempo(bpm); s.setDuracionMs(duration);
        s.setValence(valence); s.setEnergy(.5); s.setDanceability(.5);
        s.setAcousticness(.5); s.setInstrumentalness(.5);
        return s;
    }
}
