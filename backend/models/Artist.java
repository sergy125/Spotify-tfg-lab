package models;

/** Identidad del artista tal como la devuelve Spotify. */
public record Artist(String id, String nombre, String href, String imageUrl) {
    public Artist(String id, String nombre, String href) {
        this(id, nombre, href, null);
    }
}
