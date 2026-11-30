package game;

import models.Song;

/** Optional live smoke test: makes a Deezer request and plays three seconds locally. */
public class DeezerLiveTest {
    public static void main(String[] args) throws Exception {
        Song song = new Song("demo", "Yellow Submarine (Remastered 2009)", "The Beatles",
                "Revolver", 157000, null, "", "GBAYE0601498");
        DeezerClient.Preview preview = new DeezerClient().findPreview(song)
                .orElseThrow(() -> new AssertionError("Deezer did not return a preview"));
        System.out.println("Preview encontrado: " + preview.link());
        long start = System.nanoTime();
        new PreviewPlayer().play(preview.audio());
        System.out.println("Reproducción de tres segundos completada (descarga + reproducción: "
                + ((System.nanoTime() - start) / 1_000_000) + " ms).");
    }
}
