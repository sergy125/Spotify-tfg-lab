package game;

/** Error que la API puede devolver con un mensaje y un estado HTTP. */
public class GameException extends RuntimeException {
    public final int status;

    public GameException(int status, String message) {
        super(message);
        this.status = status;
    }
}
