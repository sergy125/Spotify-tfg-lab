package game;

import com.google.gson.*;
import models.Song;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.util.*;

/** Busca en Deezer el audio de una canción por ISRC o por título y artista. */
public class DeezerClient {
    public static class Preview {
        private final URI audio;
        private final String link;
        private final String image;

        public Preview(URI audio, String link) {
            this(audio, link, "");
        }

        public Preview(URI audio, String link, String image) {
            this.audio = audio;
            this.link = link;
            this.image = image;
        }

        public URI audio() {
            return audio;
        }

        public String image() {
            return image;
        }

        public String link() {
            return link;
        }
    }
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    public Optional<Preview> findPreview(Song song) throws IOException, InterruptedException {
        // Las canciones del juego de artista ya tienen un identificador de Deezer.
        if (song.getId() != null && song.getId().matches("deezer:[0-9]+")) {
            return preview(get("/track/" + song.getId().substring(7)));
        }
        String isrc = song.getIsrc();
        if (isrc != null && isrc.matches("[A-Za-z0-9-]+")) {
            JsonObject track = get("/track/isrc:" + isrc.replace("-", ""));
            if (normalize(isrc).equals(normalize(string(track, "isrc")))) {
                Optional<Preview> preview = preview(track);
                if (preview.isPresent()) return preview;
            }
        }
        String query = "track:\"" + song.getNombre().replace("\"", "")
                + "\" artist:\"" + song.getArtistas().split(",")[0].replace("\"", "") + "\"";
        JsonObject result = get("/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8) + "&limit=10");
        if (!result.has("data")) return Optional.empty();
        for (JsonElement element : result.getAsJsonArray("data")) {
            JsonObject track = element.getAsJsonObject();
            if (matches(song, track)) {
                Optional<Preview> preview = preview(track);
                if (preview.isPresent()) return preview;
            }
        }
        return Optional.empty();
    }

    public List<Song> findArtistSongs(String artist) throws IOException, InterruptedException {
        List<Song> songs = new ArrayList<>();
        String query = URLEncoder.encode(artist, StandardCharsets.UTF_8);
        JsonObject artists = get("/search/artist?q=" + query + "&limit=10");
        if (!artists.has("data")) return songs;

        String artistId = "";
        for (JsonElement element : artists.getAsJsonArray("data")) {
            JsonObject match = element.getAsJsonObject();
            if (normalize(string(match, "name")).equals(normalize(artist))) {
                artistId = string(match, "id");
                break;
            }
        }
        if (artistId.isEmpty()) return songs;
        JsonObject result = get("/artist/" + artistId + "/top?limit=100");
        if (!result.has("data")) return songs;
        for (JsonElement element : result.getAsJsonArray("data")) {
            JsonObject track = element.getAsJsonObject();
            if (!track.has("artist")) continue;
            String name = string(track.getAsJsonObject("artist"), "name");
            if (!normalize(name).equals(normalize(artist))) continue;
            if (preview(track).isEmpty()) continue;

            Song song = new Song();
            song.setId("deezer:" + string(track, "id"));
            song.setNombre(string(track, "title"));
            song.setArtistas(name);
            songs.add(song);
        }
        return songs;
    }

    static boolean matches(Song song, JsonObject track) {
        // No aceptar otra versión de la canción, como un directo o un remix.
        if (!normalize(song.getNombre()).equals(normalize(string(track, "title")))) return false;
        if (!track.has("artist") || !track.get("artist").isJsonObject()) return false;
        String artist = normalize(string(track.getAsJsonObject("artist"), "name"));
        if (artist.isEmpty()) return false;
        for (String songArtist : song.getArtistas().split(",")) {
            if (normalize(songArtist).equals(artist)) return true;
        }
        return false;
    }

    static Optional<Preview> preview(JsonObject track) {
        String audio = string(track, "preview");
        if (audio.isBlank()) return Optional.empty();
        try {
            URI uri = URI.create(audio);
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null
                    || !uri.getHost().endsWith(".dzcdn.net")) return Optional.empty();
            String image = "";
            if (track.has("album") && track.get("album").isJsonObject()) {
                image = string(track.getAsJsonObject("album"), "cover_xl");
                if (image.isBlank()) image = string(track.getAsJsonObject("album"), "cover_big");
            }
            return Optional.of(new Preview(uri, string(track, "link"), image));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    protected JsonObject get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.deezer.com" + path))
                .timeout(Duration.ofSeconds(15)).GET().build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("Deezer respondió HTTP " + response.statusCode());
        try {
            JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
            if (json.has("error")) {
                JsonObject error = json.getAsJsonObject("error");
                if (error.has("code") && error.get("code").getAsInt() == 800) return new JsonObject();
                throw new IOException("Deezer: " + string(error, "message"));
            }
            return json;
        } catch (JsonParseException | IllegalStateException ex) {
            throw new IOException("Respuesta inválida de Deezer", ex);
        }
    }

    static String normalize(String value) {
        if (value == null) return "";
        // Quitar acentos, pasar a minúsculas y conservar solo letras y números.
        String text = Normalizer.normalize(value, Normalizer.Form.NFD);
        text = text.replaceAll("\\p{M}", "");
        text = text.toLowerCase(Locale.ROOT);
        return text.replaceAll("[^\\p{L}\\p{N}]", "");
    }
    private static String string(JsonObject json, String key) {
        if (!json.has(key) || json.get(key).isJsonNull()) return "";
        return json.get(key).getAsString();
    }
}
