package game;

import database.MusicDatabase;
import models.Song;
import java.io.*;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

/** Deja elegir uno de los diez últimos artistas distintos del historial. */
public class ArtistGame {
    private final MusicDatabase database;
    private final Scanner input;
    private final PrintStream out;
    private final DeezerClient deezer;
    private final SongGame game;

    public ArtistGame(MusicDatabase database, Scanner input) {
        this(database, input, System.out, new DeezerClient(), new PreviewPlayer(), new Random());
    }

    ArtistGame(MusicDatabase database, Scanner input, PrintStream out,
               DeezerClient deezer, PreviewPlayer player, Random random) {
        this.database = database;
        this.input = input;
        this.out = out;
        this.deezer = deezer;
        this.game = new SongGame(input, out, deezer, player, random);
    }

    public void play(String userId) throws InterruptedException {
        try {
            List<String> artists = recentArtists(database.getListeningHistory(userId));
            if (artists.isEmpty()) {
                out.println("No tienes artistas en el historial. Actualiza tu historial primero.");
                return;
            }
            out.println("¿Con qué artista quieres jugar? (últimos diez artistas distintos)");
            for (int i = 0; i < artists.size(); i++) {
                out.println((i + 1) + ". " + artists.get(i));
            }
            out.println("0. Volver");
            int choice = readArtist(artists.size());
            if (choice == 0) return;

            String artist = artists.get(choice - 1);
            out.println("Buscando canciones de " + artist + " en Deezer…");
            game.play(deezer.findArtistSongs(artist));
        } catch (SQLException | IOException ex) {
            out.println("No se pudo preparar el juego de artista: " + ex.getMessage());
        }
    }

    static List<String> recentArtists(Map<String, Song> history) {
        // El historial llega sin ordenar: ordenar las fechas de más nueva a más antigua.
        List<String> dates = new ArrayList<>(history.keySet());
        dates.sort(Comparator.comparing(Instant::parse).reversed());
        List<String> artists = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String date : dates) {
            String names = history.get(date).getArtistas();
            if (names == null) continue;
            for (String name : names.split(",")) {
                name = name.trim();
                String key = DeezerClient.normalize(name);
                if (!key.isEmpty() && !seen.contains(key)) {
                    seen.add(key);
                    artists.add(name);
                    if (artists.size() == 10) return artists;
                }
            }
        }
        return artists;
    }

    private int readArtist(int maximum) {
        while (input.hasNextLine()) {
            try {
                int choice = Integer.parseInt(input.nextLine().trim());
                if (choice >= 0 && choice <= maximum) return choice;
            } catch (NumberFormatException ignored) {
            }
            out.println("Introduce un número entre 0 y " + maximum + ".");
        }
        return 0;
    }
}
