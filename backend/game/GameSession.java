package game;

import models.Song;
import java.io.IOException;
import java.time.Instant;
import java.util.*;

/** Las preguntas y la puntuación, sin consola, HTTP ni reproducción local. */
public class GameSession {
    public final String id = UUID.randomUUID().toString();
    public final Instant expiresAt = Instant.now().plusSeconds(1800);
    public int previewErrors;
    public int previewCount;
    private final List<Question> questions = new ArrayList<>();
    private int answered;
    private int score;
    private Instant deadline;
    private int lastOption = -1;
    private Map<String, Object> lastResult;

    public static GameSession prepare(Collection<Song> songs, DeezerClient deezer, Random random)
            throws InterruptedException {
        List<Song> candidates = SongGame.uniqueSongs(songs);
        if (candidates.size() < 3) {
            throw new GameException(422, "Necesitas al menos tres canciones distintas disponibles para jugar.");
        }
        Collections.shuffle(candidates, random);
        GameSession game = new GameSession();
        List<Song> playableSongs = new ArrayList<>();
        List<DeezerClient.Preview> previews = new ArrayList<>();
        for (Song song : candidates) {
            try {
                Optional<DeezerClient.Preview> preview = deezer.findPreview(song);
                if (preview.isPresent()) {
                    playableSongs.add(song);
                    previews.add(preview.get());
                }
            } catch (IOException ex) {
                game.previewErrors++;
            }
            if (previews.size() == 5) break;
        }
        if (previews.isEmpty()) {
            if (game.previewErrors > 0) throw new GameException(503, "No se pudieron obtener previews de Deezer. Vuelve a intentarlo.");
            throw new GameException(422, "No se encontraron previews disponibles. No se ha iniciado la partida.");
        }
        game.previewCount = previews.size();
        for (int round = 0; round < 5; round++) {
            int index = round % previews.size();
            Song correct = playableSongs.get(index);
            List<Song> wrong = new ArrayList<>(candidates);
            wrong.remove(correct);
            Collections.shuffle(wrong, random);
            List<Song> options = new ArrayList<>();
            options.add(wrong.get(0));
            options.add(wrong.get(1));
            options.add(correct);
            Collections.shuffle(options, random);
            game.questions.add(new Question(correct, previews.get(index), options));
        }
        return game;
    }

    public Question current() {
        return answered < 5 ? questions.get(answered) : null;
    }

    public int score() { return score; }
    public int answered() { return answered; }

    // La consola conserva su funcionamiento sin límite de tiempo.
    public boolean answer(int option) {
        Question question = current();
        boolean correct = option > 0 && question.options.get(option - 1) == question.correct;
        if (correct) score++;
        answered++;
        deadline = null;
        return correct;
    }

    public Map<String, Object> state() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("gameId", id);
        result.put("status", current() == null ? "finished" : "playing");
        result.put("score", score);
        result.put("answered", answered);
        result.put("totalRounds", 5);
        result.put("audioSeconds", 3);
        result.put("timeLimitSeconds", 15);
        result.put("repeatedSongs", previewCount < 5);
        if (current() != null) {
            Question question = current();
            List<Map<String, Object>> options = new ArrayList<>();
            for (int i = 0; i < question.options.size(); i++) {
                Song song = question.options.get(i);
                options.add(Map.of("number", i + 1, "title", song.getNombre(), "artists", song.getArtistas()));
            }
            Map<String, Object> round = new LinkedHashMap<>();
            round.put("number", answered + 1);
            round.put("previewUrl", question.preview.audio().toString());
            round.put("imageUrl", question.preview.image());
            round.put("options", options);
            round.put("started", deadline != null);
            double remaining = deadline == null ? 15 : Math.max(0, (deadline.toEpochMilli() - System.currentTimeMillis()) / 1000.0);
            round.put("remainingSeconds", remaining);
            result.put("round", round);
        }
        return result;
    }

    public Map<String, Object> startRound(int round) {
        checkRound(round);
        if (deadline == null) deadline = Instant.now().plusSeconds(15);
        return state();
    }

    public Map<String, Object> submit(int round, int option) {
        if (option < 0 || option > 3) throw new GameException(400, "Elige una opción entre 1 y 3, o 0 si terminó el tiempo.");
        // Repetir una petición tras un fallo de red no suma otra ronda.
        if (round == answered && option == lastOption && lastResult != null) return lastResult;
        checkRound(round);
        if (deadline == null) throw new GameException(409, "Primero debes iniciar el audio de esta ronda.");
        boolean timedOut = !Instant.now().isBefore(deadline);
        if (option == 0 && !timedOut) throw new GameException(409, "Todavía queda tiempo para responder.");
        Question question = current();
        int correctOption = question.options.indexOf(question.correct) + 1;
        boolean correct = answer(timedOut ? 0 : option);
        Map<String, Object> result = state();
        result.put("feedback", Map.of("round", round, "correct", correct, "timedOut", timedOut,
                "correctOption", correctOption, "title", question.correct.getNombre(),
                "artists", question.correct.getArtistas(), "deezerUrl", question.preview.link()));
        lastOption = option;
        lastResult = result;
        return result;
    }

    private void checkRound(int round) {
        if (current() == null || round != answered + 1) throw new GameException(409, "La ronda ya ha cambiado. Recupera la partida actual.");
    }

    public static class Question {
        public final Song correct;
        public final DeezerClient.Preview preview;
        public final List<Song> options;

        Question(Song correct, DeezerClient.Preview preview, List<Song> options) {
            this.correct = correct;
            this.preview = preview;
            this.options = options;
        }
    }
}
