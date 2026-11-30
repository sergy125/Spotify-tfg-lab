package game;

import database.MusicDatabase;
import models.Song;
import java.io.PrintStream;
import java.sql.SQLException;
import java.util.*;

/** Selecciona el historial o el top short y arranca el juego común. */
public class HistoryGame {
    private final MusicDatabase database;
    private final PrintStream out;
    private final SongGame game;

    public HistoryGame(MusicDatabase database, Scanner input) {
        this(database, input, System.out, new DeezerClient(), new PreviewPlayer(), new Random());
    }

    HistoryGame(MusicDatabase database, Scanner input, PrintStream out,
                DeezerClient deezer, PreviewPlayer player, Random random) {
        this.database = database;
        this.out = out;
        this.game = new SongGame(input, out, deezer, player, random);
    }

    public void play(String userId) throws InterruptedException {
        try {
            Collection<Song> songs = database.getListeningHistory(userId).values();
            if (songs.isEmpty()) {
                out.println("No tienes historial registrado. Usaremos tu top 50 short guardado.");
                songs = database.getTopTracks(userId, MusicDatabase.TopPeriod.SHORT_TERM).values();
            }
            game.play(songs);
        } catch (SQLException ex) {
            out.println("No se pudieron cargar tus canciones: " + ex.getMessage());
        }
    }
}
