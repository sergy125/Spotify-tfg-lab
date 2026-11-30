package game;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Descarga un preview temporal, reproduce tres segundos y borra el archivo. */
public class PreviewPlayer {
    public void play(URI uri) throws IOException, InterruptedException {
        boolean mac = System.getProperty("os.name").toLowerCase().contains("mac");
        Path file = Files.createTempFile("deezer-game-", ".mp3");
        Process process = null;
        try {
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(20)).GET().build();
            HttpResponse<Path> response = http.send(request, HttpResponse.BodyHandlers.ofFile(file));
            if (response.statusCode() != 200 || Files.size(file) == 0) {
                throw new IOException("No se pudo obtener el preview de Deezer.");
            }
            List<String> command;
            if (mac) {
                command = List.of("/usr/bin/afplay", "-t", "3", file.toString());
            } else {
                command = List.of("ffplay", "-nodisp", "-autoexit", "-loglevel", "error", "-t", "3", file.toString());
            }
            try {
                process = new ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            } catch (IOException ex) {
                if (mac) throw new IOException("No se pudo iniciar afplay.", ex);
                throw new IOException("Instala ffplay (FFmpeg) para reproducir el audio.", ex);
            }
            if (!process.waitFor(10, TimeUnit.SECONDS)) throw new IOException("El reproductor no responde.");
            if (process.exitValue() != 0) throw new IOException("El reproductor no pudo reproducir el preview.");
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                process.waitFor();
            }
            Files.deleteIfExists(file);
        }
    }
}
