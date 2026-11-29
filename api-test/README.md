# API Test con Expo

App de pruebas de la API Java, hecha con **Expo, React Native y TypeScript**,
como `spotify-app`. Xcode proporciona el simulador de iPhone.

## Abrirla en el Mac

Primero arranca `ApiMain` desde `backend/`, con las variables de Spotify
configuradas. Para probar en el simulador usa
`SPOTIFY_REDIRECT_URI=http://127.0.0.1:8888/callback` y registra exactamente esa
dirección en el panel de Spotify. El puerto de la API debe ser 8888.

Después, desde `api-test/`:

```sh
npm install
npm run ios
```

Necesitas Xcode y un runtime de iOS instalado en Xcode → Settings → Components.
El comando mantiene Metro en el puerto 8082 y abre el simulador por separado.
Si la apertura automática agota su tiempo, Metro continúa activo. En Expo Go
abre `exp://127.0.0.1:8082` o pulsa `i` en la terminal.
Expo abre el simulador de iPhone mediante Xcode y carga la app. También puedes usar
`npm start` y pulsar `i`. La dirección inicial del backend es
`http://127.0.0.1:8888`, que desde el simulador apunta al Mac.

Para generar y ejecutar el proyecto nativo con Xcode:

```sh
npx expo run:ios
```

Expo genera `ios/` automáticamente. Después puedes abrir su archivo
`.xcworkspace` en Xcode. Esa carpeta está ignorada por Git. La configuración
nativa se mantiene en `app.json`.

En un iPhone físico, usa el túnel HTTPS descrito en el README del backend y cambia
la URL de la app y el callback de Spotify. La API escucha en loopback, así que
la dirección IP local del Mac no basta para acceder desde otro dispositivo.

## Pruebas disponibles

1. **Conectar Spotify** llama a `POST /auth/login` y abre el navegador. Autoriza
   Spotify. La app consulta `/auth/result` mientras el navegador está abierto
   y lo cierra automáticamente al recibir el token. El `loginId` solo identifica ese intento.
2. **Comprobar sesión guardada** consulta `GET /session`. Cierra y vuelve a abrir
   la app para comprobar la recuperación automática.
3. **Probar 10 consultas simultáneas** envía diez consultas de sesión a la vez y
   comprueba que devuelven la misma cuenta. Para probar cuentas diferentes,
   conecta otra cuenta desde otro simulador.
4. **Consultar estadísticas** pide `GET /statistics` y muestra la era de Taylor Swift, el número de escuchas, las diez últimas
   y los tops de canciones y artistas. Selecciona Corto, Medio o Largo para
   consultar cada periodo. Ejecuta Sync por separado para rellenar los
   datos de cuentas nuevas.
5. **Olvidar sesión** elimina el token de este dispositivo. La cuenta permanece
   guardada en el backend.
6. Reinicia ApiMain y comprueba la sesión. Como las sesiones del backend están en
   memoria, recibirás HTTP 401 y tendrás que conectar de nuevo.
7. Detén ApiMain y prueba una consulta para comprobar cómo se muestra el error
   de red.

El token se guarda con SecureStore, en el almacén protegido de iOS, separado por
dirección de servidor. No se muestran ni se almacenan en la app los tokens de
Spotify. Las consultas tienen un límite de 40 segundos. Durante el login puedes
cancelar la espera desde la pantalla después de cerrar el navegador.

## Responsabilidades de cada archivo

| Archivo | Qué hace |
| --- | --- |
| `index.ts` | Registra la aplicación en Expo. |
| `App.tsx` | Entrada de la app. Solo llama a `AppModule.run()`. |
| `src/application/AppModule.tsx` | Selecciona la pantalla inicial. |
| `src/api/ApiClient.ts` | Construye las consultas HTTP, interpreta JSON y comunica errores. |
| `src/session/SpotifyConnection.ts` | Abre Spotify y cierra el navegador al confirmar la conexión. |
| `src/statistics/StatisticsView.tsx` | Presenta las estadísticas en filas y permite elegir el periodo. |
| `src/statistics/Statistics.ts` | Define los datos de estadísticas que recibe la app. |
| `src/session/SessionStore.ts` | Guarda y recupera la sesión y la dirección del servidor. |
| `src/features/apiTest/useApiTest.ts` | Coordina las acciones y los datos de pantalla. |
| `src/features/apiTest/ApiTestScreen.tsx` | Presenta botones y resultados. |
| `app.json` | Configura nombre, identificador y opciones nativas de Expo. |

## Cómo leer TypeScript y React

Los archivos tienen comentarios en español. `const` declara una variable que no
se reasigna. `type` describe la forma de unos datos, por ejemplo los campos del
JSON. `class` agrupa operaciones relacionadas.

`async` indica que una función puede esperar una operación, y `await` espera
su resultado sin bloquear la interfaz. `try/catch` permite mostrar un error si
la operación falla. `Promise.all` espera varias operaciones que se iniciaron a
la vez.

`useState` guarda un dato y redibuja la pantalla cuando cambia. `useEffect`
ejecuta una acción al abrir la pantalla, como recuperar la sesión.
`useRef` conserva datos internos que no necesitan redibujar la pantalla.
El texto parecido a HTML dentro de los archivos `.tsx` describe los componentes
nativos que se muestran en el iPhone.

## Comprobar el código

Desde `api-test/`:

```sh
npm run typecheck
npm run lint
```

Referencias de Expo SDK 57
[SecureStore](https://docs.expo.dev/versions/v57.0.0/sdk/securestore/) y
[WebBrowser](https://docs.expo.dev/versions/v57.0.0/sdk/webbrowser/).
