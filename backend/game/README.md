# Juego de historial (consola)

Después de elegir tu cuenta en `Main`, selecciona **10. Juega sobre mi historial**.
Usa exclusivamente las canciones guardadas de esa cuenta. Si su historial está vacío,
usa su top short guardado (hasta 50 canciones); no importa datos ni modifica SQLite.
Si ambas fuentes están vacías, actualiza `Historial` o `top_short` desde el menú.

Cada partida tiene cinco rondas, tres opciones y tres segundos de un preview de
Deezer por ronda. Introduce 1–3; un acierto o fallo avanza a la siguiente ronda.
0 o fin de entrada cancela la partida. Al terminar muestra los aciertos sobre cinco.
Las canciones se deduplican por título y artistas. Se buscan hasta cinco previews,
primero por ISRC y después por coincidencia de título y artista. Las canciones sin
preview se omiten como preguntas, pero pueden ser opciones falsas. Con menos de
cinco previews se repiten preguntas; hacen falta tres canciones distintas como opciones.
Si falla el audio, se interrumpe sin contar esa ronda ni dar un resultado ficticio sobre cinco.

No requiere cuenta ni Premium de Deezer. Necesita red y salida de audio en el
ordenador del backend: `afplay` incluido en macOS, o `ffplay` (FFmpeg) en otros sistemas.
Se reproduce el inicio del preview, que no tiene por qué coincidir con el inicio de
la canción. El MP3 se guarda temporalmente y se borra al finalizar su reproducción.
La disponibilidad depende de Deezer; el acceso técnico no constituye una licencia
para publicar un juego ni elimina las condiciones de Spotify sobre sus datos.

Compila desde `backend/` (Java 21+):

```sh
javac -cp 'lib/*' -d /tmp/spotify-backend-classes Main.java BackendConsole.java models/*.java database/*.java spotify/*.java processor/*.java audiofeatures/*.java statistics/*.java game/*.java
java --enable-native-access=ALL-UNNAMED -cp '/tmp/spotify-backend-classes:lib/*' Main
```

Pruebas sin red ni sonido, incluyendo cinco rondas, puntuación, separación de usuario,
fallback, deduplicación, fin de entrada y fallos de audio:

```sh
javac -cp '/tmp/spotify-backend-classes:lib/*' -d /tmp/spotify-backend-classes tests/game/HistoryGameTest.java
java --enable-native-access=ALL-UNNAMED -ea -cp '/tmp/spotify-backend-classes:lib/*' game.HistoryGameTest
```

Prueba opcional real (consulta Deezer y hace sonar tres segundos):

```sh
javac -cp '/tmp/spotify-backend-classes:lib/*' -d /tmp/spotify-backend-classes tests/game/DeezerLiveTest.java
java -cp '/tmp/spotify-backend-classes:lib/*' game.DeezerLiveTest
```

## Juego por artista (opción 11)

Muestra los diez últimos artistas distintos del historial guardado de la cuenta,
ordenando las escuchas por fecha, de más reciente a más antigua. En colaboraciones
se incluyen los artistas separados por comas que guarda el backend. Si no hay
historial, pide actualizarlo; esta modalidad no usa el top short.

Elige un artista: se busca su identificador en Deezer y se consultan hasta 100
canciones de su top. Se conservan las coincidencias de artista con preview. De esa lista se escogen canciones
al azar; pueden ser canciones que nunca hayas escuchado. Las tres opciones pertenecen
al artista elegido. La partida mantiene tres segundos, cinco rondas y puntuación final.

Las clases se reparten así:

- `HistoryGame`: carga historial o top short.
- `ArtistGame`: muestra artistas recientes y obtiene canciones del elegido.
- `SongGame`: lógica compartida de opciones, rondas, respuestas y puntuación.
- `DeezerClient`: búsqueda de canciones y previews.
- `PreviewPlayer`: reproducción de tres segundos y borrado del archivo temporal.

Prueba del juego por artista, sin red ni sonido:

```sh
javac -cp '/tmp/spotify-backend-classes:lib/*' -d /tmp/spotify-backend-classes tests/game/ArtistGameTest.java
java --enable-native-access=ALL-UNNAMED -ea -cp '/tmp/spotify-backend-classes:lib/*' game.ArtistGameTest
```

## Juegos por API y en API TEST (SwiftUI)

`ApiMain` expone ambos juegos con la misma sesión `Authorization: Bearer <token>`
que `/statistics`. El usuario siempre sale de esa sesión, nunca de un parámetro.
Las rutas de creación reemplazan la partida anterior del usuario. Las partidas
viven en memoria durante treinta minutos y se pierden al reiniciar la API.

| Petición | Función |
| --- | --- |
| `POST /games/history` | Crea cinco rondas desde historial, o top short si está vacío. |
| `GET /games/artists` | Devuelve `artists`, los diez últimos artistas distintos. |
| `POST /games/artist?artist=...` | Crea una partida del artista elegido de esa lista. Codifica el nombre como parámetro URL. |
| `GET /games/current` | Recupera la partida actual y su tiempo restante. |
| `POST /games/round/start?gameId=...&round=1` | Inicia los quince segundos de la ronda; repetir no reinicia el plazo. |
| `POST /games/answer?gameId=...&round=1&option=2` | Comprueba la opción y devuelve la siguiente ronda o el resultado final. |
| `POST /games/answer?gameId=...&round=1&option=0` | Agotado el plazo, cuenta un fallo y avanza. No se acepta antes de tiempo. |
| `DELETE /games/current` | Cancela la partida del usuario. |

Cada estado incluye `gameId`, `status` (`playing` o `finished`), `score`, `answered`,
`totalRounds` (5), `audioSeconds` (3), `timeLimitSeconds` (15), `repeatedSongs` y,
si falta jugar, `round` con `number`, `previewUrl`, `imageUrl`, `options`, `started`
y `remainingSeconds`. Las opciones tienen `number` (1–3), `title` y `artists`.
La respuesta correcta solo aparece en `feedback` después de responder, junto al
resultado, `timedOut` y el enlace a Deezer. El estado final no incluye `round`.
La creación desde historial indica también `source`: `history` o `topShort`.

El cliente descarga el audio, después inicia el plazo y reproduce los primeros tres
segundos. La portada se muestra difuminada y al tocarla repite el fragmento sin
reiniciar el tiempo. La interfaz envía `option=0` al agotarse la barra; cualquier
respuesta llegada fuera de plazo también cuenta como fallo en el servidor.
La duración de reproducción la controla el cliente: la URL es el preview completo.
Si vuelve del segundo plano, recupera el plazo original, sin conceder más tiempo.

Errores: 401 sin sesión; 400 con parámetros inválidos; 404 sin partida o caducada;
409 con partida/ronda antigua o timeout anticipado; 422 sin suficientes canciones
(o sin previews); 503 si falla la base de datos o el proveedor. Reenviar la última
respuesta idéntica devuelve el mismo resultado sin sumar otra ronda.

`GameSession` prepara las preguntas y cuenta los aciertos tanto para consola como
para API. `GameService` selecciona los datos de cada modalidad y guarda las partidas.
`SongGame` queda como interfaz de consola; conserva el comportamiento sin cronómetro.
La API no ejecuta `afplay`: el audio suena en el dispositivo cliente.

Prueba HTTP con base de datos y Deezer simulados (abre solo un puerto local temporal):

```sh
javac -cp 'lib/*' -d /tmp/spotify-backend-classes ApiMain.java api/*.java models/*.java database/*.java spotify/*.java statistics/*.java game/*.java tests/api/GameApiTest.java
SPOTIFY_CLIENT_ID=test SPOTIFY_CLIENT_SECRET=test java --enable-native-access=ALL-UNNAMED -ea -cp '/tmp/spotify-backend-classes:lib/*' api.GameApiTest
```
