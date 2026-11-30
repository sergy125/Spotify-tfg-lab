package game;

import com.google.gson.*;
import database.MusicDatabase;
import models.Song;
import java.io.*;
import java.net.URI;
import java.util.*;

public class ArtistGameTest {
    static Song song(String name, String artist) {
        Song song = new Song();
        song.setNombre(name);
        song.setArtistas(artist);
        return song;
    }

    public static void main(String[] args) throws Exception {
        HashMap<String, Song> history = new HashMap<>();
        for (int i = 1; i <= 12; i++) {
            history.put(String.format("2026-11-16T10:%02d:00Z", i), song("Song", "Artist " + i));
        }
        history.put("2026-11-16T10:13:00Z", song("Collaboration", "Artist 12, Guest"));
        List<String> artists = ArtistGame.recentArtists(history);
        assert artists.size() == 10;
        assert artists.get(0).equals("Artist 12") && artists.get(1).equals("Guest");
        assert artists.get(2).equals("Artist 11");
        assert !artists.contains("Artist 1");
        assert ArtistGame.recentArtists(new HashMap<>()).isEmpty();

        MusicDatabase database = new MusicDatabase() {
            @Override public HashMap<String, Song> getListeningHistory(String userId) {
                assert userId.equals("selected-user");
                return history;
            }
        };
        int[] searches = {0};
        DeezerClient deezer = new DeezerClient() {
            @Override public List<Song> findArtistSongs(String artist) {
                assert artist.equals("Guest");
                searches[0]++;
                List<Song> songs = new ArrayList<>();
                for (int i = 0; i < 6; i++) songs.add(song("New song " + i, artist));
                return songs;
            }
            @Override public Optional<Preview> findPreview(Song song) {
                assert song.getArtistas().equals("Guest");
                return Optional.of(new Preview(URI.create("https://test.dzcdn.net/audio.mp3"), "Deezer"));
            }
        };
        int[] plays = {0};
        PreviewPlayer player = new PreviewPlayer() {
            @Override public void play(URI uri) { plays[0]++; }
        };
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new ArtistGame(database, new Scanner("invalid\n15\n2\n1\n2\n3\n1\n2\n"),
                new PrintStream(output), deezer, player, new Random(7)).play("selected-user");
        assert searches[0] == 1 && plays[0] == 5;
        assert output.toString().contains("Partida terminada. Has acertado");
        new ArtistGame(database, new Scanner("0\n"), new PrintStream(output), deezer, player, new Random()).play("selected-user");
        assert searches[0] == 1;

        DeezerClient search = new DeezerClient() {
            @Override protected JsonObject get(String path) {
                if (path.startsWith("/track/")) {
                    assert path.equals("/track/123");
                    return JsonParser.parseString("{\"preview\":\"https://test.dzcdn.net/a.mp3\"}").getAsJsonObject();
                }
                if (path.startsWith("/search/artist?q=")) {
                    return JsonParser.parseString("{\"data\":[{\"id\":7,\"name\":\"Guest\"}]}").getAsJsonObject();
                }
                assert path.equals("/artist/7/top?limit=100");
                return JsonParser.parseString("{\"data\":["
                        + "{\"id\":123,\"title\":\"A song\",\"artist\":{\"name\":\"Guest\"},\"preview\":\"https://test.dzcdn.net/a.mp3\"},"
                        + "{\"id\":124,\"title\":\"Wrong artist\",\"artist\":{\"name\":\"Other\"},\"preview\":\"https://test.dzcdn.net/b.mp3\"},"
                        + "{\"id\":125,\"title\":\"No audio\",\"artist\":{\"name\":\"Guest\"},\"preview\":\"\"}]}").getAsJsonObject();
            }
        };
        List<Song> songs = search.findArtistSongs("Guest");
        assert songs.size() == 1 && songs.get(0).getId().equals("deezer:123");
        assert search.findPreview(songs.get(0)).isPresent();
        System.out.println("ArtistGameTest OK");
    }
}
