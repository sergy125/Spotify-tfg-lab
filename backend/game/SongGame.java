package game;

import models.Song;
import java.io.*;
import java.util.*;

/** Prepara las canciones, muestra las cinco rondas y cuenta los aciertos. */
public class SongGame {
    private final Scanner input;
    private final PrintStream out;
    private final DeezerClient deezer;
    private final PreviewPlayer player;
    private final Random random;

    public SongGame(Scanner input, PrintStream out, DeezerClient deezer,
                    PreviewPlayer player, Random random) {
        this.input = input;
        this.out = out;
        this.deezer = deezer;
        this.player = player;
        this.random = random;
    }

    public void play(Collection<Song> songs) throws InterruptedException {
        GameSession game;
        out.println("Buscando previews en Deezer…");
        try {
            game = GameSession.prepare(songs, deezer, random);
        } catch (GameException ex) {
            out.println(ex.getMessage());
            return;
        }
        if (game.previewErrors > 0) out.println("No se pudieron consultar " + game.previewErrors + " canciones en Deezer.");
        if (game.previewCount < 5) out.println("Hay menos de cinco previews: algunas canciones se repetirán.");
        while (game.current() != null) {
            GameSession.Question question = game.current();
            int round = game.answered();
            out.println("\nRonda " + (round + 1) + "/5. ¿Qué canción suena?");
            for (int i = 0; i < question.options.size(); i++) {
                out.println((i + 1) + ". " + label(question.options.get(i)));
            }
            try {
                player.play(question.preview.audio());
            } catch (IOException ex) {
                out.println("Partida interrumpida: " + ex.getMessage());
                out.println("Aciertos: " + game.score() + " de " + round + " rondas completadas.");
                return;
            }
            out.println("Elige 1, 2 o 3 (0 para salir):");
            int answer = readAnswer();
            if (answer == 0) {
                out.println("Partida cancelada. Aciertos: " + game.score() + " de " + round + " rondas completadas.");
                return;
            }
            if (game.answer(answer)) out.println("¡Correcto!");
            else out.println("Incorrecto. Era: " + label(question.correct));
            out.println("Audio: Deezer — " + question.preview.link());
        }
        out.println("\nPartida terminada. Has acertado " + game.score() + " de 5.");
    }

    static List<Song> uniqueSongs(Collection<Song> songs) {
        List<Song> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Song song : songs) {
            if (song.getNombre() == null || song.getNombre().isBlank()
                    || song.getArtistas() == null || song.getArtistas().isBlank()) {
                continue;
            }
            String key = DeezerClient.normalize(song.getNombre()) + ":"
                    + DeezerClient.normalize(song.getArtistas());
            if (!seen.contains(key)) {
                seen.add(key);
                result.add(song);
            }
        }
        return result;
    }

    private int readAnswer() {
        while (input.hasNextLine()) {
            try {
                int value = Integer.parseInt(input.nextLine().trim());
                if (value >= 0 && value <= 3) return value;
            } catch (NumberFormatException ignored) { }
            out.println("Introduce 1, 2 o 3 (0 para salir).");
        }
        return 0;
    }
    private static String label(Song song) {
        return song.getNombre() + " — " + song.getArtistas();
    }

}
