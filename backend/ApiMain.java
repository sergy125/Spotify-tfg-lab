import api.ApiModule;
import database.MusicDatabase;
import spotify.SpotifyAuth;

import java.nio.file.Files;
import java.nio.file.Path;

public class ApiMain {
    public static void main(String[] args) throws Exception {
        Path config = Path.of("api-url.txt");
        if (!Files.isRegularFile(config)) config = Path.of("backend", "api-url.txt");
        String callback = System.getenv("SPOTIFY_REDIRECT_URI");
        if (callback == null && Files.isRegularFile(config)) {
            callback = Files.readString(config).strip().replaceFirst("/$", "") + "/callback";
        }
        SpotifyAuth spotify = callback == null ? new SpotifyAuth() : new SpotifyAuth(
                System.getenv("SPOTIFY_CLIENT_ID"), System.getenv("SPOTIFY_CLIENT_SECRET"), callback);
        new ApiModule(new MusicDatabase(), spotify).run();
    }
}
