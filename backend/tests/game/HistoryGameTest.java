package game;

import com.google.gson.*;
import database.MusicDatabase;
import models.Song;
import java.io.*;
import java.net.URI;
import java.util.*;

public class HistoryGameTest {
    static Song song(String id) { return new Song(id, "Song " + id, "Artist", "Album", 10000, 1, "", "TEST" + id); }
    static class Database extends MusicDatabase {
        boolean empty; int topCalls; String user;
        @Override public HashMap<String, Song> getListeningHistory(String userId) {
            user = userId;
            HashMap<String, Song> result = new HashMap<>();
            if (!empty) { for (int i = 1; i <= 6; i++) result.put("play" + i, song("" + i)); result.put("repeat", song("1")); }
            return result;
        }
        @Override public HashMap<Integer, Song> getTopTracks(String userId, TopPeriod period) {
            assert userId.equals(user) && period == TopPeriod.SHORT_TERM;
            topCalls++;
            HashMap<Integer, Song> result = new HashMap<>();
            for (int i = 1; i <= 6; i++) result.put(i, song("" + i));
            return result;
        }
    }
    static class Player extends PreviewPlayer {
        List<URI> played = new ArrayList<>(); boolean fail;
        @Override public void play(URI uri) throws IOException { if (fail) throw new IOException("test audio failure"); played.add(uri); }
    }
    static String run(Database db, Player player, String answers, boolean previews) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        DeezerClient deezer = new DeezerClient() {
            @Override public Optional<Preview> findPreview(Song song) {
                return previews ? Optional.of(new Preview(URI.create("https://test.dzcdn.net/" + song.getId()), "https://www.deezer.com/track/" + song.getId())) : Optional.empty();
            }
        };
        new HistoryGame(db, new Scanner(answers), new PrintStream(output), deezer, player, new Random(7)).play("selected-user");
        return output.toString();
    }
    public static void main(String[] args) throws Exception {
        Database db = new Database(); Player player = new Player();
        String result = run(db, player, "bad\n4\n1\n2\n3\n1\n2\n", true);
        assert db.user.equals("selected-user") && db.topCalls == 0;
        assert player.played.size() == 5 && new HashSet<>(player.played).size() == 5;
        long score = result.lines().filter(line -> line.equals("¡Correcto!")).count();
        assert result.contains("Has acertado " + score + " de 5.") : result;
        for (String round : result.split("Ronda ")) {
            if (!round.matches("(?s)^[1-5]/5.*")) continue;
            List<String> options = round.lines().filter(line -> line.matches("^[123]\\. .*" )).toList();
            assert options.size() == 3 && new HashSet<>(options).size() == 3;
        }
        db = new Database(); db.empty = true; player = new Player();
        assert run(db, player, "1\n1\n1\n1\n1\n", true).contains("top 50 short");
        assert db.topCalls == 1 && player.played.size() == 5;
        player = new Player();
        assert run(new Database(), player, "", false).contains("No se encontraron previews");
        assert player.played.isEmpty();
        player = new Player(); player.fail = true;
        assert run(new Database(), player, "1\n", true).contains("0 rondas completadas");
        assert !run(new Database(), new Player(), "", true).contains("Partida terminada");
        assert SongGame.uniqueSongs(List.of(song("1"), song("1"))).size() == 1;
        JsonObject track = JsonParser.parseString("{\"title\":\"Song 1\",\"artist\":{\"name\":\"Artist\"}}").getAsJsonObject();
        assert DeezerClient.matches(song("1"), track);
        track.addProperty("title", "Song 1 (Live)"); assert !DeezerClient.matches(song("1"), track);
        track.addProperty("preview", "https://evil.example/test.mp3"); assert DeezerClient.preview(track).isEmpty();
        track.addProperty("preview", "https://test.dzcdn.net/test.mp3");
        track.add("album", JsonParser.parseString("{\"cover_xl\":\"https://images.example/cover.jpg\"}"));
        assert DeezerClient.preview(track).orElseThrow().image().endsWith("cover.jpg");
        DeezerClient exact = new DeezerClient() {
            @Override protected JsonObject get(String path) {
                assert path.equals("/track/isrc:TEST1");
                return JsonParser.parseString("{\"isrc\":\"TEST1\",\"preview\":\"https://test.dzcdn.net/test.mp3\",\"link\":\"https://www.deezer.com/track/1\"}").getAsJsonObject();
            }
        };
        assert exact.findPreview(song("1")).isPresent();
        System.out.println("HistoryGameTest OK");
    }
}
